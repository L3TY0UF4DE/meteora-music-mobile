package com.thomaswiebe.jellytune.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import org.jetbrains.skia.Image

private object RemoteImageCache {
    private val client = HttpClient()
    private val cache = mutableMapOf<String, ImageBitmap>()

    fun clear() { cache.clear() }

    suspend fun load(url: String): ImageBitmap? {
        cache[url]?.let { return it }
        return try {
            val response = client.get(url)
            if (response.status.value !in 200..299) return null
            val bytes: ByteArray = response.body()
            val bitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()
            cache[url] = bitmap
            bitmap
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }
}

fun clearArtworkCache() = RemoteImageCache.clear()

/** Shared replacement for Coil's AsyncImage; enough for remote Jellyfin artwork. */
@Composable
fun AsyncImage(
    model: String,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    var bitmap by remember(model) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(model) { bitmap = RemoteImageCache.load(model) }
    val current = bitmap ?: return
    Image(
        bitmap = current,
        contentDescription = contentDescription,
        contentScale = contentScale,
        alpha = alpha,
        modifier = modifier.fillMaxSize()
    )
}
