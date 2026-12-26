package com.thomaswiebe.jellytune.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.thomaswiebe.jellytune.core.AppSettings
import com.thomaswiebe.jellytune.core.DebugLogin
import com.thomaswiebe.jellytune.core.LibraryStore
import com.thomaswiebe.jellytune.core.SessionStore
import com.thomaswiebe.jellytune.ui.theme.AppBackground
import com.thomaswiebe.jellytune.ui.theme.MeteoraTheme
import kotlinx.coroutines.delay

@Composable
fun MeteoraBetaApp(debugLogin: DebugLogin? = null) {
    MeteoraTheme {
        val feedback = remember { QueueFeedbackState() }
        var showLaunch by rememberSaveable { mutableStateOf(!AppSettings.shouldSkipSplash()) }
        var showHolidayMessage by rememberSaveable { mutableStateOf(false) }
        var launchFlowReady by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(showLaunch) {
            if (!showLaunch) {
                if (!AppSettings.hasSeenHolidayMessage()) {
                    delay(360)
                    showHolidayMessage = true
                } else {
                    launchFlowReady = true
                }
            }
        }

        LaunchedEffect(launchFlowReady) {
            if (!launchFlowReady) return@LaunchedEffect
            delay(600)
            UpdateManager.runLaunchChecks()
        }

        CompositionLocalProvider(LocalQueueFeedback provides feedback) {
            Box(Modifier.fillMaxSize()) {
                BetaAppRoot(debugLogin)

                AnimatedVisibility(
                    visible = showLaunch,
                    modifier = Modifier.fillMaxSize(),
                    exit = fadeOut(tween(300))
                ) {
                    LaunchSplash(onFinished = { showLaunch = false })
                }

                if (showHolidayMessage) {
                    HolidayGreetingDialog(
                        onDismiss = {
                            AppSettings.markHolidayMessageSeen()
                            showHolidayMessage = false
                            launchFlowReady = true
                        }
                    )
                }

                QueueToastHost(feedback)

                if (SnowState.enabled) SnowfallOverlay()

                if (SnowState.showGame) SantaGameDialog { SnowState.closeGame() }

                UpdateHost()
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
