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
 * Shared update dialogs. Unlike Android there is no APK download, unknown
 * sources permission prompt or package-installer hand-off on iOS, so these
 * dialogs are informational and links open in the system browser through
 * Compose's UriHandler.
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
                    "This Beta build doesn't download or install updates itself.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Text(
                    "Open the GitHub release to read the full notes and see the download options.",
                    color = ThemeColors.textTertiary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onViewRelease,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ThemeColors.accent)
            ) {
                Text("View on GitHub", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text("Later", color = ThemeColors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
