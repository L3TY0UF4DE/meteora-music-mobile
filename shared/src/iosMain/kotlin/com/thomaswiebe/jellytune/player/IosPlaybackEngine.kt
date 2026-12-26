@file:OptIn(ExperimentalForeignApi::class)

package com.thomaswiebe.jellytune.player

import com.thomaswiebe.jellytune.core.AppSettings
import com.thomaswiebe.jellytune.core.PlaybackReporter
import com.thomaswiebe.jellytune.core.SessionStore
import com.thomaswiebe.jellytune.data.MediaItem
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowAirPlay
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.addPeriodicTimeObserverForInterval
import platform.AVFoundation.removeTimeObserver
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerTimeControlStatusPaused
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.error
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.status
import platform.AVFoundation.timeControlStatus
import platform.AVFoundation.volume
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_after
import platform.darwin.dispatch_time
import platform.darwin.DISPATCH_TIME_NOW
import kotlin.math.abs

/**
 * AVPlayer-backed [PlaybackEngine] for iOS.
 *
 * [PlayerController] is the single source of truth for the queue, index and
 * playback state. Every transport command mutates the controller through its
 * state setters so the Compose UI (mini player, Now Playing, queue sheet)
 * observes the same values as the Android service. The queue snapshot is
 * written by [PlayerController.setQueue] on queue/index changes; while audio
 * is actually playing the tiny position record is refreshed through
 * [PlaybackSnapshotStore.savePosition].
 *
 * All AVPlayer access happens on the main thread. Commands are forwarded to
 * the main queue when called elsewhere, and item-end / failure notifications
 * plus the position ticker are delivered on the main queue.
 */
class IosPlaybackEngine internal constructor() : PlaybackEngine {
    private val player = AVPlayer()
    private val notificationCenter = NSNotificationCenter.defaultCenter
    private val reporter = PlaybackReporter()

    private var initialized = false
    private var timeObserver: Any? = null
    private var tickCount = 0

    /** Incremented for every loaded item; late callbacks from older items are ignored. */
    private var loadToken: Long = 0L
    private var failedToken: Long = -1L

    private var observedItem: AVPlayerItem? = null
    private val notificationObservers = mutableListOf<Any>()

    /** Whether playback should be running (the user's intent), as opposed to AVPlayer's transient state. */
    private var playWhenReady = false

    /** Seek that must wait until the new AVPlayerItem reaches readyToPlay (restore). */
    private var pendingSeekSeconds: Double? = null

    /** Target of an in-flight seek, kept on screen until AVPlayer catches up. */
    private var seekTargetSeconds: Double? = null
    private var seekSerial: Long = 0L

    private var volumeValue = 1f
    private var audioSessionConfigured = false
    private var pausedForSystemInterruption = false
    private val sessionNotificationObservers = mutableListOf<Any>()
    private val nowPlayingCenter by lazy { IosNowPlayingCenter(this) }

    // MARK: - Binding

    /**
     * Binds this engine to [PlayerController], restores the persisted volume
     * and prepares the playback audio session. Idempotent.
     */
    internal fun attach(): IosPlaybackEngine {
        runOnMain {
            PlayerController.attach(this)
            if (!initialized) {
                initialized = true
                val savedVolume = AppSettings.playerVolume()
                volumeValue = savedVolume
                player.volume = savedVolume
                PlayerController.setVolumeState(savedVolume)
                configureAudioSession()
                reporter.configure(SessionStore.client())
                nowPlayingCenter.install()
            }
        }
        return this
    }

    /** Stops playback, unbinds from [PlayerController] and releases observers. */
    internal fun detach() {
        runOnMain {
            stopLocked()
            PlayerController.detach(this)
            initialized = false
            for (observer in sessionNotificationObservers) {
                notificationCenter.removeObserver(observer)
            }
            sessionNotificationObservers.clear()
            audioSessionConfigured = false
        }
    }

    // MARK: - PlaybackEngine

    override fun play(items: List<MediaItem>, startingAt: Int) {
        if (items.isEmpty()) return
        runOnMain {
            val startIndex = startingAt.coerceIn(0, items.lastIndex)
            val previous = previousPositionForReport()
            PlayerController.setQueue(items, startIndex)
            startTrack(autoplay = true, requestedStartAt = 0.0, previousPositionOverride = previous)
        }
    }

    override fun togglePlayPause() {
        runOnMain { togglePlayPauseLocked() }
    }

    override fun setVolume(value: Float) {
        runOnMain {
            val clamped = if (value.isNaN()) 0f else value.coerceIn(0f, 1f)
            volumeValue = clamped
            player.volume = clamped
            PlayerController.setVolumeState(clamped)
            AppSettings.setPlayerVolume(clamped)
        }
    }

    override fun next() {
        runOnMain { jumpBy(1) }
    }

    override fun previous() {
        runOnMain { jumpBy(-1) }
    }

    override fun seek(to: Double) {
        runOnMain { seekLocked(to) }
    }

    override fun jumpToQueueIndex(target: Int) {
        runOnMain {
            val queue = PlayerController.queue.value
            if (target !in queue.indices || target == PlayerController.index.value) return@runOnMain
            val previous = previousPositionForReport()
            PlayerController.setQueue(queue, target)
            startTrack(autoplay = true, requestedStartAt = 0.0, previousPositionOverride = previous)
        }
    }

    override fun retryCurrentTrack() {
        runOnMain {
            if (PlayerController.currentItem == null) return@runOnMain
            startTrack(autoplay = true, requestedStartAt = 0.0)
        }
    }

    override fun stop() {
        runOnMain { stopLocked() }
    }

    override fun restore(queue: List<MediaItem>, index: Int, positionSeconds: Double): Boolean {
        if (queue.isEmpty() || index !in queue.indices) return false
        val target = PlaybackSnapshotValidation.clampPosition(positionSeconds, queue[index])
        runOnMain {
            // setQueue persists the queue/index and the restored position.
            val previous = previousPositionForReport()
            PlayerController.setQueue(queue, index, target)
            PlayerController.setPlayback(false, false)
            startTrack(
                autoplay = false,
                requestedStartAt = target,
                previousPositionOverride = previous
            )
        }
        return true
    }

    // MARK: - Commands (main thread only)

    private fun togglePlayPauseLocked() {
        pausedForSystemInterruption = false
        val item = PlayerController.currentItem ?: return
        val current = player.currentItem
        if (failedToken == loadToken || current == null || current.status == AVPlayerItemStatusFailed) {
            // Play after a failure retries the track from its beginning, matching Android.
            startTrack(autoplay = true, requestedStartAt = 0.0)
            return
        }

        if (playWhenReady) {
            playWhenReady = false
            player.pause()
            PlayerController.setPlayback(false, false)
            val position = livePosition(item)
            PlaybackSnapshotStore.savePosition(item.id, position)
            reporter.configure(SessionStore.client())
            reporter.progress(position, isPaused = true, force = true)
            return
        }

        var resumePosition = livePosition(item)
        // The queue-end path clears the snapshot. If Play is pressed on that ended
        // queue again, re-arm the snapshot for this new run (also mirrors Android).
        if (!PlaybackSnapshotStore.hasQueueSnapshot()) {
            val queue = PlayerController.queue.value
            val queueIndex = PlayerController.index.value
            if (queue.getOrNull(queueIndex) != null) {
                PlaybackSnapshotStore.saveQueue(queue, queueIndex, resumePosition)
            }
        }

        // AVPlayer stays parked at the end of the last item after the queue finishes.
        val duration = effectiveDuration(item, current)
        val raw = CMTimeGetSeconds(player.currentTime())
        if (duration > 0.0 && raw.isFinite() && raw >= duration - 0.05 && seekTargetSeconds == null) {
            performSeek(0.0, loadToken)
            resumePosition = 0.0
        }

        playWhenReady = true
        PlayerController.setError(null)
        activateAudioSession()
        reporter.configure(SessionStore.client())
        reporter.resumeOrStart(item, resumePosition)
        PlayerController.setPlayback(false, true)
        player.play()
        tickLocked()
    }

    private fun jumpBy(delta: Int) {
        val queue = PlayerController.queue.value
        val target = PlayerController.index.value + delta
        if (target !in queue.indices) return
        val previous = previousPositionForReport()
        // Default snapshot position 0.0: the new current track starts at its beginning.
        PlayerController.setQueue(queue, target)
        startTrack(autoplay = true, requestedStartAt = 0.0, previousPositionOverride = previous)
    }

    private fun seekLocked(requested: Double) {
        if (!requested.isFinite()) return
        val item = PlayerController.currentItem ?: return
        val current = player.currentItem
        val duration = effectiveDuration(item, current)
        val clamped = if (duration > 0.0) requested.coerceIn(0.0, duration) else requested.coerceAtLeast(0.0)

        // A direct seek supersedes a restore seek that is still waiting for readiness.
        pendingSeekSeconds = null
        PlaybackSnapshotStore.savePosition(item.id, clamped)
        PlayerController.setPosition(clamped)
        reporter.configure(SessionStore.client())
        reporter.progress(clamped, isPaused = !playWhenReady, force = true)

        if (failedToken == loadToken || current == null) return
        if (current.status != AVPlayerItemStatusReadyToPlay) {
            // AVPlayer may ignore a seek before the item is ready; the ticker re-applies it.
            pendingSeekSeconds = clamped
        }
        performSeek(clamped, loadToken)
    }

    private fun stopLocked() {
        val item = PlayerController.currentItem
        val position = if (item != null) livePosition(item) else PlayerController.position.value.coerceAtLeast(0.0)
        reporter.configure(SessionStore.client())
        reporter.stop(position = position, failed = false)

        loadToken += 1
        seekSerial += 1
        failedToken = -1L
        playWhenReady = false
        pendingSeekSeconds = null
        seekTargetSeconds = null
        stopTicker()
        removeItemObservers()
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        deactivateAudioSession()
        PlayerController.reset()
        nowPlayingCenter.clear()
    }

    // MARK: - Track loading

    /**
     * Loads the item currently selected in [PlayerController]. Callers update
     * the queue/index through [PlayerController.setQueue] first where needed.
     * [requestedStartAt] is only non-zero for restore, which stays paused.
     */
    private fun previousPositionForReport(): Double {
        val item = PlayerController.currentItem
        return if (item != null) livePosition(item) else PlayerController.position.value.coerceAtLeast(0.0)
    }

    private fun startTrack(
        autoplay: Boolean,
        requestedStartAt: Double,
        previousPositionOverride: Double? = null
    ) {
        val item = PlayerController.currentItem ?: return
        val previousPosition = previousPositionOverride ?: livePosition(item)
        val client = SessionStore.client()
        reporter.configure(client)
        reporter.stop(position = previousPosition, failed = false)

        loadToken += 1
        val token = loadToken
        seekSerial += 1
        failedToken = -1L
        pendingSeekSeconds = null
        seekTargetSeconds = null
        tickCount = 0
        removeItemObservers()
        player.pause()

        val startAt = PlaybackSnapshotValidation.clampPosition(requestedStartAt, item)
        PlayerController.setError(null)
        PlayerController.setPosition(startAt)
        PlayerController.setDuration(if (item.duration > 0.0) item.duration else 0.0)
        PlayerController.setPlayback(false, autoplay)
        PlaybackSnapshotStore.savePosition(item.id, startAt)
        playWhenReady = autoplay
        if (startAt > 0.0) {
            pendingSeekSeconds = startAt
            seekTargetSeconds = startAt
        }

        val url = client?.streamURL(item)?.let { NSURL.URLWithString(it) }
        if (url == null) {
            failedToken = token
            playWhenReady = false
            pendingSeekSeconds = null
            seekTargetSeconds = null
            stopTicker()
            player.replaceCurrentItemWithPlayerItem(null)
            PlayerController.setPlayback(false, false)
            PlayerController.setError("This track can't be streamed.")
            nowPlayingCenter.clear()
            return
        }

        val avItem = AVPlayerItem(uRL = url)
        observedItem = avItem
        addItemObservers(avItem, token)
        player.volume = volumeValue
        player.replaceCurrentItemWithPlayerItem(avItem)
        startTicker()

        if (autoplay) {
            activateAudioSession()
            reporter.start(item = item, position = startAt, previousPosition = previousPosition)
            player.play()
            tickLocked()
        } else {
            // Restore leaves playback paused at the saved timestamp until the user presses Play.
            player.pause()
            ensureRestoreSeekSettlesLocked(token)
        }
        nowPlayingCenter.update()
    }

    /**
     * AVPlayer doesn't invoke its periodic time observer when a paused item is
     * replaced. Poll briefly so a restored pause position is actually seeked
     * (and shown on the lock screen) before the user presses Play.
     */
    private fun ensureRestoreSeekSettlesLocked(token: Long, attempt: Int = 0) {
        if (token != loadToken) return
        tickLocked()
        if (attempt >= 40 || (pendingSeekSeconds == null && seekTargetSeconds == null)) return
        dispatch_after(
            dispatch_time(DISPATCH_TIME_NOW, 250_000_000L),
            dispatch_get_main_queue()
        ) {
            ensureRestoreSeekSettlesLocked(token, attempt + 1)
        }
    }

    // MARK: - Ticker and AVPlayer state

    private fun startTicker() {
        stopTicker()
        // AVPlayer's periodic observer runs on the main queue with the media clock
        // (NSTimer didn't fire reliably under the Compose iOS host).
        timeObserver = player.addPeriodicTimeObserverForInterval(
            CMTimeMakeWithSeconds(TICK_INTERVAL_SECONDS, 600),
            dispatch_get_main_queue()
        ) { _ -> tickLocked() }
    }

    private fun stopTicker() {
        timeObserver?.let { player.removeTimeObserver(it) }
        timeObserver = null
    }

    private fun tickLocked() {
        val item = PlayerController.currentItem ?: return
        val token = loadToken
        val avItem = player.currentItem ?: return
        if (avItem != observedItem) return

        if (avItem.status == AVPlayerItemStatusFailed) {
            handleFailureLocked(token)
            return
        }
        if (failedToken == token) return

        if (avItem.status == AVPlayerItemStatusReadyToPlay) {
            val pending = pendingSeekSeconds
            if (pending != null) {
                pendingSeekSeconds = null
                performSeek(pending, token)
            }
            val avDuration = CMTimeGetSeconds(avItem.duration)
            if (avDuration.isFinite() && avDuration > 0.0) {
                if (abs(avDuration - PlayerController.duration.value) > 0.5) {
                    PlayerController.setDuration(avDuration)
                }
            }
        }

        val duration = effectiveDuration(item, avItem)
        val raw = CMTimeGetSeconds(player.currentTime())
        val rawValid = raw.isFinite() && raw >= 0.0
        val rawClamped = if (rawValid) {
            if (duration > 0.0) raw.coerceIn(0.0, duration) else raw
        } else 0.0

        val target = seekTargetSeconds
        if (target != null) {
            // Keep the requested timestamp visible until AVPlayer has actually seeked there.
            val clampedTarget = if (duration > 0.0) target.coerceIn(0.0, duration) else target.coerceAtLeast(0.0)
            PlayerController.setPosition(clampedTarget)
            if (avItem.status == AVPlayerItemStatusReadyToPlay && rawValid &&
                abs(rawClamped - clampedTarget) <= SEEK_SETTLED_TOLERANCE
            ) {
                seekTargetSeconds = null
            }
        } else if (rawValid) {
            PlayerController.setPosition(rawClamped)
        }

        // Fallback for the rare case where the end notification is missed: AVPlayer
        // rests at the item duration with timeControlStatus paused.
        if (playWhenReady && avItem.status == AVPlayerItemStatusReadyToPlay &&
            target == null && pendingSeekSeconds == null && duration > 0.0 && rawValid &&
            rawClamped >= duration - END_EPSILON &&
            player.timeControlStatus == AVPlayerTimeControlStatusPaused
        ) {
            handleItemEndedLocked(token)
            return
        }

        val timeControl = player.timeControlStatus
        val actuallyPlaying = playWhenReady && avItem.status == AVPlayerItemStatusReadyToPlay &&
            timeControl == AVPlayerTimeControlStatusPlaying
        val buffering = playWhenReady && !actuallyPlaying
        PlayerController.setPlayback(actuallyPlaying, buffering)
        nowPlayingCenter.update()

        if (actuallyPlaying) {
            val position = PlayerController.position.value
            val seekSettled = seekTargetSeconds == null && pendingSeekSeconds == null
            if (seekSettled) {
                reporter.configure(SessionStore.client())
                reporter.progress(position, isPaused = false)
                tickCount += 1
                if (tickCount % 2 == 0) {
                    // 0.5s cadence: only the tiny position record is rewritten here.
                    PlaybackSnapshotStore.savePosition(item.id, position)
                }
            }
        }
    }

    /** Applies a seek to the current AVPlayerItem. [requested] is clamped to the effective duration. */
    private fun performSeek(requested: Double, token: Long) {
        if (token != loadToken) return
        val item = PlayerController.currentItem ?: return
        val avItem = player.currentItem ?: return
        if (observedItem != avItem) return
        if (!requested.isFinite()) return

        val duration = effectiveDuration(item, avItem)
        val target = if (duration > 0.0) requested.coerceIn(0.0, duration) else requested.coerceAtLeast(0.0)
        seekTargetSeconds = target
        PlayerController.setPosition(target)
        seekSerial += 1
        val serial = seekSerial

        val time = CMTimeMakeWithSeconds(target, SEEK_TIMESCALE)
        val zero = CMTimeMake(0, SEEK_TIMESCALE)
        player.seekToTime(time, zero, zero) { finished ->
            runOnMain {
                if (token != loadToken || serial != seekSerial) return@runOnMain
                if (finished) {
                    seekTargetSeconds = null
                    syncPositionFromPlayerLocked(token)
                } else {
                    seekTargetSeconds = null
                    syncPositionFromPlayerLocked(token)
                }
            }
        }
    }

    private fun syncPositionFromPlayerLocked(token: Long) {
        if (token != loadToken) return
        val item = PlayerController.currentItem ?: return
        val avItem = player.currentItem ?: return
        if (seekTargetSeconds != null || pendingSeekSeconds != null) return
        val raw = CMTimeGetSeconds(player.currentTime())
        if (!raw.isFinite() || raw < 0.0) return
        val duration = effectiveDuration(item, avItem)
        val position = if (duration > 0.0) raw.coerceIn(0.0, duration) else raw
        PlayerController.setPosition(position)
    }

    // MARK: - Item lifecycle

    /** Registers per-item notifications. Callers clear the previous item via [removeItemObservers] first. */
    private fun addItemObservers(avItem: AVPlayerItem, token: Long) {
        val queue = NSOperationQueue.mainQueue
        notificationObservers += notificationCenter.addObserverForName(
            AVPlayerItemDidPlayToEndTimeNotification,
            avItem,
            queue
        ) { _ ->
            runOnMain {
                if (token == loadToken && observedItem == avItem && player.currentItem == avItem) {
                    handleItemEndedLocked(token)
                }
            }
        }
        notificationObservers += notificationCenter.addObserverForName(
            AVPlayerItemFailedToPlayToEndTimeNotification,
            avItem,
            queue
        ) { _ ->
            runOnMain {
                if (token == loadToken && observedItem == avItem && player.currentItem == avItem) {
                    handleFailureLocked(token)
                }
            }
        }
    }

    private fun removeItemObservers() {
        for (observer in notificationObservers) {
            notificationCenter.removeObserver(observer)
        }
        notificationObservers.clear()
        observedItem = null
    }

    /** End of an item, either from the notification or the ticker fallback. */
    private fun handleItemEndedLocked(token: Long) {
        if (token != loadToken) return
        val queue = PlayerController.queue.value
        val index = PlayerController.index.value
        val item = queue.getOrNull(index) ?: return

        if (index + 1 < queue.size) {
            val previous = livePosition(item)
            // Default snapshot position 0.0 for the next track.
            PlayerController.setQueue(queue, index + 1)
            startTrack(autoplay = true, requestedStartAt = 0.0, previousPositionOverride = previous)
            return
        }

        // End of the queue: keep the last track selected and visible, pause it at
        // its beginning, and invalidate the restore snapshot. If the user presses
        // Play again, togglePlayPause re-arms the snapshot for the new run.
        val duration = effectiveDuration(item, player.currentItem)
        val endPosition = if (duration > 0.0) duration else PlayerController.position.value
        reporter.configure(SessionStore.client())
        reporter.stop(position = endPosition, failed = false)

        playWhenReady = false
        pendingSeekSeconds = null
        failedToken = -1L
        player.pause()
        PlayerController.setPlayback(false, false)
        PlaybackSnapshotStore.clear()
        PlayerController.setPosition(0.0)
        tickCount = 0

        if (player.currentItem?.status == AVPlayerItemStatusReadyToPlay) {
            performSeek(0.0, token)
        }
    }

    private fun handleFailureLocked(token: Long) {
        if (token != loadToken || failedToken == token) return
        failedToken = token
        val item = PlayerController.currentItem ?: return
        val duration = effectiveDuration(item, player.currentItem)

        var position = livePosition(item)
        val lastKnown = PlayerController.position.value
        if (lastKnown.isFinite() && lastKnown > position) position = lastKnown
        if (duration > 0.0) position = position.coerceIn(0.0, duration)

        playWhenReady = false
        pendingSeekSeconds = null
        seekTargetSeconds = null
        seekSerial += 1
        player.pause()

        PlayerController.setPlayback(false, false)
        PlayerController.setPosition(position)
        if (duration > 0.0) PlayerController.setDuration(duration)
        if (PlayerController.errorMessage.value == null) {
            PlayerController.setError(
                "Couldn't play \u201C${item.name}\u201D. Check your connection; " +
                    "if it keeps failing, this audio format may not be supported."
            )
        }
        PlaybackSnapshotStore.savePosition(item.id, position)
        reporter.configure(SessionStore.client())
        reporter.stop(position = position, failed = true)
        nowPlayingCenter.update()
    }

    // MARK: - Helpers

    private fun effectiveDuration(item: MediaItem, avItem: AVPlayerItem?): Double {
        val avDuration = avItem?.let { CMTimeGetSeconds(it.duration) } ?: Double.NaN
        if (avDuration.isFinite() && avDuration > 0.0) return avDuration
        val metadataDuration = item.duration
        return if (metadataDuration.isFinite() && metadataDuration > 0.0) metadataDuration else 0.0
    }

    /** Best current position: pending seek target, then AVPlayer's clock, then controller state. */
    private fun livePosition(item: MediaItem): Double {
        val duration = effectiveDuration(item, player.currentItem)
        val target = seekTargetSeconds
        if (target != null) {
            return if (duration > 0.0) target.coerceIn(0.0, duration) else target.coerceAtLeast(0.0)
        }
        val raw = CMTimeGetSeconds(player.currentTime())
        if (raw.isFinite() && raw >= 0.0) {
            return if (duration > 0.0) raw.coerceIn(0.0, duration) else raw
        }
        val stored = PlayerController.position.value
        if (!stored.isFinite()) return 0.0
        return if (duration > 0.0) stored.coerceIn(0.0, duration) else stored.coerceAtLeast(0.0)
    }

    // MARK: - Audio session

    private fun configureAudioSession() {
        if (audioSessionConfigured) return
        audioSessionConfigured = true
        val session = AVAudioSession.sharedInstance()
        val options = AVAudioSessionCategoryOptionAllowBluetoothA2DP or
            AVAudioSessionCategoryOptionAllowAirPlay
        session.setCategory(
            AVAudioSessionCategoryPlayback,
            AVAudioSessionModeDefault,
            options,
            null
        )

        sessionNotificationObservers += notificationCenter.addObserverForName(
            AVAudioSessionInterruptionNotification,
            session,
            NSOperationQueue.mainQueue
        ) { notification ->
            val info = notification?.userInfo ?: return@addObserverForName
            val type = (info[AVAudioSessionInterruptionTypeKey] as? Number)?.toLong()
            when (type) {
                AVAudioSessionInterruptionTypeBegan.toLong() -> {
                    if (playWhenReady) {
                        pausedForSystemInterruption = true
                        pauseForSystemInterruptionLocked()
                    }
                }
                else -> {
                    val option = (info[AVAudioSessionInterruptionOptionKey] as? Number)?.toLong() ?: 0L
                    if (pausedForSystemInterruption &&
                        (option and AVAudioSessionInterruptionOptionShouldResume.toLong()) != 0L) {
                        togglePlayPauseLocked()
                    }
                    pausedForSystemInterruption = false
                }
            }
        }

        sessionNotificationObservers += notificationCenter.addObserverForName(
            AVAudioSessionRouteChangeNotification,
            session,
            NSOperationQueue.mainQueue
        ) { notification ->
            val info = notification?.userInfo ?: return@addObserverForName
            val reason = (info[AVAudioSessionRouteChangeReasonKey] as? Number)?.toLong()
            if (reason == AVAudioSessionRouteChangeReasonOldDeviceUnavailable.toLong() && playWhenReady) {
                pausedForSystemInterruption = false
                pauseForSystemInterruptionLocked()
            }
        }
    }

    private fun pauseForSystemInterruptionLocked() {
        playWhenReady = false
        player.pause()
        PlayerController.setPlayback(false, false)
        val item = PlayerController.currentItem ?: return
        val position = livePosition(item)
        PlaybackSnapshotStore.savePosition(item.id, position)
        reporter.configure(SessionStore.client())
        reporter.progress(position, isPaused = true, force = true)
        nowPlayingCenter.update()
    }

    private fun activateAudioSession() {
        configureAudioSession()
        AVAudioSession.sharedInstance().setActive(true, null)
    }

    private fun deactivateAudioSession() {
        if (!audioSessionConfigured) return
        AVAudioSession.sharedInstance().setActive(
            false,
            AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation,
            null
        )
    }

    private companion object {
        const val TICK_INTERVAL_SECONDS = 0.25
        const val SEEK_TIMESCALE = 600
        const val SEEK_SETTLED_TOLERANCE = 0.2
        const val END_EPSILON = 0.05
    }
}

private inline fun runOnMain(crossinline block: () -> Unit) {
    if (NSThread.isMainThread()) {
        block()
    } else {
        dispatch_async(dispatch_get_main_queue()) { block() }
    }
}

private val iosPlaybackEngine: IosPlaybackEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    IosPlaybackEngine().also { it.attach() }
}

/**
 * Returns the process-wide iOS [IosPlaybackEngine], creating and attaching it
 * to [PlayerController] on first use. `MainViewController()` calls this before
 * the Compose UI starts, so `PlayerController.playFromUser` and friends work
 * without any platform-specific wiring in shared UI code.
 *
 * Safe to call more than once; the same attached engine is returned.
 */
fun attachIosPlaybackEngine(): IosPlaybackEngine = iosPlaybackEngine
