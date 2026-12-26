@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.thomaswiebe.jellytune.player

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes
import platform.MediaPlayer.MPMediaItemArtwork
import platform.UIKit.UIImage

private val artworkClient = HttpClient {
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
        requestTimeoutMillis = 30_000
    }
}

internal suspend fun loadNowPlayingArtwork(url: String): MPMediaItemArtwork? = withContext(Dispatchers.Default) {
    try {
        val response = artworkClient.get(url)
        if (response.status.value !in 200..299) return@withContext null
        val bytes: ByteArray = response.body()
        if (bytes.isEmpty()) return@withContext null
        val data = bytes.usePinned { pinned ->
            NSData.dataWithBytes(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
        val image = UIImage(data = data) ?: return@withContext null
        MPMediaItemArtwork(boundsSize = image.size) { _ -> image }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}
