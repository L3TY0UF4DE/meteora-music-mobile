package com.thomaswiebe.jellytune.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler

/**
 * Shared update dialog host, meant to live near the app root so both the
 * launch checks and Settings can surface UpdateManager state.
 *
 * iOS checks the release for its IPA asset but does not install updates
 * automatically. The dialog opens the IPA or release page in the system
 * browser through Compose's UriHandler instead.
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
            onOpenIpa = {
                val url = available.ipaURL
                UpdateManager.dismissUpdatePrompt()
                if (url == null) {
                    UpdateManager.showMessage(
                        "No iOS IPA Available",
                        "This release doesn't list an iOS IPA yet. Open the GitHub release " +
                            "for details.",
                        "View Release",
                        available.releaseURL
                    )
                } else if (runCatching { uriHandler.openUri(url) }.isFailure) {
                    UpdateManager.showMessage(
                        "Couldn't Open the IPA",
                        "Open $url in your browser to download the iOS IPA from GitHub.",
                        "View Release",
                        available.releaseURL
                    )
                }
            },
            onViewRelease = {
                val url = available.releaseURL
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
