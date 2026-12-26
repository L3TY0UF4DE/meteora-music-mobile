package com.thomaswiebe.jellytune.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.thomaswiebe.jellytune.core.DebugLogin
import com.thomaswiebe.jellytune.core.LibraryStore
import com.thomaswiebe.jellytune.core.SessionStore
import com.thomaswiebe.jellytune.ui.theme.AppBackground
import com.thomaswiebe.jellytune.ui.theme.MeteoraTheme

@Composable
fun MeteoraBetaApp(debugLogin: DebugLogin? = null) {
    MeteoraTheme {
        val feedback = remember { QueueFeedbackState() }
        CompositionLocalProvider(LocalQueueFeedback provides feedback) {
            Box(Modifier.fillMaxSize()) {
                BetaAppRoot(debugLogin)
                QueueToastHost(feedback)
                if (SnowState.enabled) SnowfallOverlay()
                if (SnowState.showGame) SantaGameDialog { SnowState.closeGame() }
            }
        }
    }
}

@Composable
private fun BetaAppRoot(debugLogin: DebugLogin?) {
    val session by SessionStore.session.collectAsState()

    Box(Modifier.fillMaxSize()) {
        AppBackground()

        val current = session
        if (current != null) {
            val library = LibraryStore.instance
            if (library == null || library.userID != current.userID) {
                val client = remember(current) { SessionStore.client() }
                if (client != null) LibraryStore.create(client, current.userID)
            }
            MainScreen()
        } else {
            LoginScreen(debugLogin) { newSession ->
                SessionStore.signIn(newSession)
                LibraryStore.reset()
                SessionStore.client()?.let { client ->
                    LibraryStore.create(client, newSession.userID)
                }
            }
        }
    }
}
