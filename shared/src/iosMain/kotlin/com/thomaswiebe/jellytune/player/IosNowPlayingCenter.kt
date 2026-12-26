@file:OptIn(ExperimentalForeignApi::class)

package com.thomaswiebe.jellytune.player

import kotlinx.cinterop.ExperimentalForeignApi
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemPropertyAlbumTitle
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyDefaultPlaybackRate
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess

/** Lock-screen and Control Center metadata + transport commands for the AVPlayer engine. */
internal class IosNowPlayingCenter(private val engine: IosPlaybackEngine) {
    private val infoCenter = MPNowPlayingInfoCenter.defaultCenter()
    private val commandCenter = MPRemoteCommandCenter.sharedCommandCenter()
    private var installed = false

    fun clear() {
        infoCenter.nowPlayingInfo = null
    }

    fun install() {
        if (installed) return
        installed = true

        commandCenter.playCommand.enabled = true
        commandCenter.playCommand.addTargetWithHandler { _ ->
            if (!PlayerController.isPlaying.value && !PlayerController.isBuffering.value) {
                engine.togglePlayPause()
            }
            MPRemoteCommandHandlerStatusSuccess
        }

        commandCenter.pauseCommand.enabled = true
        commandCenter.pauseCommand.addTargetWithHandler { _ ->
            if (PlayerController.isPlaying.value || PlayerController.isBuffering.value) {
                engine.togglePlayPause()
            }
            MPRemoteCommandHandlerStatusSuccess
        }

        commandCenter.togglePlayPauseCommand.enabled = true
        commandCenter.togglePlayPauseCommand.addTargetWithHandler { _ ->
            engine.togglePlayPause()
            MPRemoteCommandHandlerStatusSuccess
        }

        commandCenter.nextTrackCommand.enabled = true
        commandCenter.nextTrackCommand.addTargetWithHandler { _ ->
            engine.next()
            MPRemoteCommandHandlerStatusSuccess
        }

        commandCenter.previousTrackCommand.enabled = true
        commandCenter.previousTrackCommand.addTargetWithHandler { _ ->
            engine.previous()
            MPRemoteCommandHandlerStatusSuccess
        }

        commandCenter.changePlaybackPositionCommand.enabled = true
        commandCenter.changePlaybackPositionCommand.addTargetWithHandler { event ->
            val positionEvent = event as? MPChangePlaybackPositionCommandEvent
            if (positionEvent != null) engine.seek(positionEvent.positionTime)
            MPRemoteCommandHandlerStatusSuccess
        }
    }

    /** Called from the engine's main-thread ticker and on state transitions. */
    fun update() {
        val item = PlayerController.currentItem
        if (item == null) {
            infoCenter.nowPlayingInfo = null
            return
        }

        val duration = PlayerController.duration.value
        val playing = PlayerController.isPlaying.value
        val info = mutableMapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to item.name,
            MPMediaItemPropertyArtist to (item.artistLine ?: ""),
            MPMediaItemPropertyAlbumTitle to (item.album ?: ""),
            MPNowPlayingInfoPropertyElapsedPlaybackTime to PlayerController.position.value,
            MPNowPlayingInfoPropertyPlaybackRate to if (playing) 1.0 else 0.0,
            MPNowPlayingInfoPropertyDefaultPlaybackRate to 1.0
        )
        if (duration > 0.0) info[MPMediaItemPropertyPlaybackDuration] = duration
        infoCenter.nowPlayingInfo = info
    }
}
