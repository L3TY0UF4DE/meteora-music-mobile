package com.thomaswiebe.jellytune.data

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** In-memory lyrics cache mirroring the iOS LyricsService. */
object LyricsCache {
    private val cache = mutableMapOf<String, LyricsResult>()
    private val tasks = mutableMapOf<String, Deferred<LyricsResult>>()

    suspend fun result(track: MediaItem, client: JellyfinClient): LyricsResult {
        cache[track.id]?.let { cached ->
            if (cached is LyricsResult.Found || cached is LyricsResult.NotFound) return cached
        }
        tasks[track.id]?.let { return it.await() }

        return coroutineScope {
            val task = async {
                try {
                    val response = client.lyrics(track.id)
                    val document = response?.let { LyricsParser.makeDocument(it) }
                    if (document != null) LyricsResult.Found(document) else LyricsResult.NotFound
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    LyricsResult.Failed
                }
            }
            tasks[track.id] = task
            try {
                val result = task.await()
                when (result) {
                    is LyricsResult.Found -> cache[track.id] = result
                    is LyricsResult.NotFound -> cache[track.id] = result
                    is LyricsResult.Failed -> Unit
                }
                result
            } finally {
                if (tasks[track.id] === task) tasks.remove(track.id)
            }
        }
    }

    fun clear() {
        tasks.clear()
        cache.clear()
    }
}
