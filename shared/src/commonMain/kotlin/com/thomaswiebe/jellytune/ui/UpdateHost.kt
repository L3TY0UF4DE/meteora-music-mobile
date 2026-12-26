package com.thomaswiebe.jellytune.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler

/**
 * Shared update dialog host, meant to live near the app root so both the
 * launch checks and Settings can surface UpdateManager state.
 *
 * iOS has no APK download/install flow. "View on GitHub" hands the release
 * page to the system browser through Compose's UriHandler instead.
 */
@Composable
fun UpdateHost() {
    val uriHandler = LocalUriHandler.current
    val message = UpdateManager.message
    val whatsNew = UpdateManager.whatsNew
    val available = UpdateManager.availableUpdate

    when {
        message != null -> UpdateMessageDialog(message = message) {
            UpdateManager.dismissMessage()
        }

        whatsNew != null -> WhatsNewDialog(
            info = whatsNew,
            onDismiss = { UpdateManager.dismissWhatsNew() },
            onDisable = { UpdateManager.disableAutomaticWhatsNew() }
        )

        available != null -> UpdateAvailableDialog(
            release = available,
            currentVersion = UpdateManager.currentVersionName,
            onViewRelease = {
                val url = available.releaseURL
                UpdateManager.dismissUpdatePrompt()
                if (url == null) {
                    UpdateManager.showMessage(
                        "Couldn't Open the Release",
                        "This release doesn't list a GitHub release page to open."
                    )
                } else if (runCatching { uriHandler.openUri(url) }.isFailure) {
                    UpdateManager.showMessage(
                        "Couldn't Open the Release",
                        "Open $url in your browser to view the latest release on GitHub."
                    )
                }
            },
            onLater = { UpdateManager.deferUpdate() }
        )
    }
}
