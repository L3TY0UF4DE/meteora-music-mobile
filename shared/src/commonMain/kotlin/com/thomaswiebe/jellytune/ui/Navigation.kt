package com.thomaswiebe.jellytune.ui

import com.thomaswiebe.jellytune.data.MediaItem

/** Route constants for the single-activity navigation graph. */
object Routes {
    const val LOGIN = "login"
    const val MAIN = "main"
    const val NOW_PLAYING = "nowplaying"
    const val SETTINGS = "settings"
    const val ALBUM_DETAIL = "album"
    const val ARTIST_DETAIL = "artist"
}

enum class NowPlayingPanel { LYRICS, QUEUE }

/**
 * Items passed between screens. Android navigation routes carry strings, so
 * the current album/artist live here the way the iOS navigation stack carries
 * values.
 */
object AppNav {
    var selectedAlbum: MediaItem? = null
    var selectedArtist: MediaItem? = null
    var nowPlayingPanel: NowPlayingPanel = NowPlayingPanel.LYRICS

    /** Navigation actions injected by MainScreen so detail screens can push. */
    var openAlbum: ((MediaItem) -> Unit)? = null
    var openNowPlaying: (() -> Unit)? = null
}

/** Simple shared navigation stack replacing AndroidX Navigation on iOS. */
@androidx.compose.runtime.Stable
class AppNavigator(initial: String = Routes.MAIN) {
    private val stack = androidx.compose.runtime.mutableStateListOf(initial)
    val currentRoute: String get() = stack.last()
    fun navigate(route: String) { stack.add(route) }
    fun popBackStack() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@androidx.compose.runtime.Composable
fun rememberAppNavigator(): AppNavigator =
    androidx.compose.runtime.remember { AppNavigator(Routes.MAIN) }
