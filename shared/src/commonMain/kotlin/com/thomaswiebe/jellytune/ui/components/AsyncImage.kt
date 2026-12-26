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
    private const val MAX_CACHE_BYTES = 32L * 1024L * 1024L

    private val client = HttpClient()
    private val cache = LinkedHashMap<String, ImageBitmap>()
    private var cacheBytes = 0L

    fun clear() {
        cache.clear()
        cacheBytes = 0L
    }

    private fun bytes(bitmap: ImageBitmap): Long =
        bitmap.width.toLong() * bitmap.height.toLong() * 4L

    private fun put(url: String, bitmap: ImageBitmap) {
        cache.remove(url)?.let { cacheBytes -= bytes(it) }
        cache[url] = bitmap
        cacheBytes += bytes(bitmap)
        while (cacheBytes > MAX_CACHE_BYTES && cache.isNotEmpty()) {
            val oldest = cache.keys.first()
            val removed = cache.remove(oldest) ?: break
            cacheBytes -= bytes(removed)
        }
    }

    suspend fun load(url: String): ImageBitmap? {
        cache[url]?.let { cached ->
            cache.remove(url)
            cache[url] = cached
            return cached
        }
        return try {
            val response = client.get(url)
            if (response.status.value !in 200..299) return null
            val bytes: ByteArray = response.body()
            val bitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()
            put(url, bitmap)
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
