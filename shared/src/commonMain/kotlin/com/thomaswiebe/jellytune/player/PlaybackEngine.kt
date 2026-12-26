package com.thomaswiebe.jellytune.player

import com.thomaswiebe.jellytune.data.MediaItem

/** Platform playback engine implemented by the Android PlayerService and iOS AVPlayer engine. */
interface PlaybackEngine {
    fun play(items: List<MediaItem>, startingAt: Int)
    fun togglePlayPause()
    fun setVolume(value: Float)
    fun next()
    fun previous()
    fun seek(to: Double)
    fun jumpToQueueIndex(target: Int)
    fun retryCurrentTrack()
    fun stop()
    fun restore(queue: List<MediaItem>, index: Int, positionSeconds: Double): Boolean
}
