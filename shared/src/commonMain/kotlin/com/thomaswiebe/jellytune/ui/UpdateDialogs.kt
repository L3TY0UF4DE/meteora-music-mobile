package com.thomaswiebe.jellytune.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomaswiebe.jellytune.update.ReleaseInfo
import com.thomaswiebe.jellytune.ui.theme.ThemeColors

/**
 * Shared update dialogs. iOS can check for a release and open its IPA asset,
 * but installing it is a manual re-signing and sideloading step. Links open
 * in the system browser through Compose's UriHandler.
 */
@Composable
fun UpdateMessageDialog(message: UpdateMessage, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ThemeColors.surface,
        titleContentColor = Color.White,
        textContentColor = ThemeColors.textSecondary,
        title = { Text(message.title, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = { Text(message.body, fontSize = 14.sp, lineHeight = 20.sp) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK", color = ThemeColors.accentBright, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = message.linkURL?.let { url ->
            {
                TextButton(onClick = {
                    runCatching { uriHandler.openUri(url) }
                    onDismiss()
                }) {
                    Text(
                        message.linkLabel ?: "Open GitHub",
                        color = ThemeColors.accentBright,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    release: ReleaseInfo,
    currentVersion: String,
    onOpenIpa: () -> Unit,
    onViewRelease: () -> Unit,
    onLater: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = ThemeColors.surface,
        titleContentColor = Color.White,
        textContentColor = ThemeColors.textSecondary,
        title = { Text("Update Available", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Meteora Music ${release.versionName} is available — you're on $currentVersion.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Text(
                    "iOS doesn't install updates automatically. To update:",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Text(
                    "1. On a computer, open the release and download the IPA.\n" +
                        "2. Re-sign it with your own Apple ID using your usual sideloading tool.\n" +
                        "3. Install the new build over this app.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                release.ipaName?.let { name ->
                    Text(
                        "IPA: $name",
                        color = ThemeColors.textTertiary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                TextButton(onClick = onViewRelease) {
                    Text(
                        "View release notes",
                        color = ThemeColors.accentBright,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                Text(
                    "The IPA is unsigned — you need to re-sign it before installing.",
                    color = ThemeColors.textTertiary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenIpa,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ThemeColors.accent)
            ) {
                Text("Download IPA", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text("Later", color = ThemeColors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
