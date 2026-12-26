package com.thomaswiebe.jellytune.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thomaswiebe.jellytune.core.AppInfo
import com.thomaswiebe.jellytune.core.AppSettings
import com.thomaswiebe.jellytune.platform.PlatformSettings
import com.thomaswiebe.jellytune.update.GitHubReleases
import com.thomaswiebe.jellytune.update.ReleaseInfo
import com.thomaswiebe.jellytune.update.SemanticVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

data class UpdateMessage(
    val title: String,
    val body: String,
    val linkLabel: String? = null,
    val linkURL: String? = null
)

/**
 * GitHub-backed update checking and What's New state, shared by the launch
 * flow (automatic checks after the splash settles) and Settings (manual
 * checks). On iOS the update is informational: UpdateHost opens the GitHub
 * release page instead of downloading an installer.
 */
object UpdateManager {
    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    var whatsNew by mutableStateOf<WhatsNewInfo?>(null)
        private set
    var availableUpdate by mutableStateOf<ReleaseInfo?>(null)
        private set
    var message by mutableStateOf<UpdateMessage?>(null)
        private set
    var isChecking by mutableStateOf(false)
        private set
    var automaticWhatsNewEnabled by mutableStateOf(AppSettings.shouldShowAutomaticWhatsNew())
        private set

    val currentVersionName: String
        get() = AppInfo.VERSION_NAME

    private val currentVersion: SemanticVersion? =
        SemanticVersion.parse(AppInfo.VERSION_NAME)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val checkMutex = Mutex()

    /**
     * Called once after the splash (or the one-time holiday note) has settled.
     * Performs a single GitHub fetch when either the daily automatic update
     * check is due or this app version hasn't shown What's New yet.
     */
    fun runLaunchChecks() {
        scope.launch {
            val now = PlatformSettings.nowMillis()
            val updateDue = now - AppSettings.lastAutomaticUpdateCheck() >= DAY_MILLIS
            val whatsNewDue =
                AppSettings.shouldShowAutomaticWhatsNew() &&
                    AppSettings.lastSeenVersion() != AppInfo.VERSION_NAME
            if (!updateDue && !whatsNewDue) return@launch
            if (!checkMutex.tryLock()) return@launch
            isChecking = true
            try {
                if (updateDue) AppSettings.setLastAutomaticUpdateCheck(now)
                val release = GitHubReleases.fetchLatest()
                val current = currentVersion ?: return@launch

                if (updateDue && release.version > current && release.ipaURL != null) {
                    if (AppSettings.skippedUpdateTag() != release.tag) {
                        availableUpdate = release
                    }
                }

                if (whatsNewDue) {
                    AppSettings.setLastSeenVersion(AppInfo.VERSION_NAME)
                    if (release.version == current && release.notes.isNotBlank()) {
                        whatsNew = whatsNewInfo(release)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline or rate-limited: leave the What's New marker unset so
                // the next launch tries again. The daily check stamp stays set.
            } finally {
                isChecking = false
                checkMutex.unlock()
            }
        }
    }

    /** Settings → Check for Updates. Manual checks ignore the daily limit and skipped tag. */
    fun checkForUpdates(manual: Boolean = true) {
        scope.launch { runCheck(manual) }
    }

    private suspend fun runCheck(manual: Boolean) {
        if (!checkMutex.tryLock()) return
        isChecking = true
        try {
            val release = GitHubReleases.fetchLatest()
            val current = currentVersion
            if (current == null) {
                if (manual) {
                    message = UpdateMessage(
                        "Couldn't Check for Updates",
                        "This app version isn't in a format I can compare."
                    )
                }
                return
            }
            if (release.version > current) {
                if (release.ipaURL != null) {
                    availableUpdate = release
                } else if (manual) {
                    message = UpdateMessage(
                        "No iOS Update Yet",
                        "Meteora Music ${release.versionName} is out, but that release " +
                            "doesn't include an iOS IPA build.",
                        "View Release",
                        release.releaseURL
                    )
                }
            } else if (manual) {
                message = UpdateMessage(
                    "You're Up to Date",
                    "Meteora Music ${AppInfo.VERSION_NAME} is the latest version."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (manual) {
                message = UpdateMessage(
                    "Couldn't Check for Updates",
                    e.message ?: "GitHub didn't respond. Check your connection and try again."
                )
            }
        } finally {
            isChecking = false
            checkMutex.unlock()
        }
    }

    /** Settings → What's New: open the latest published release notes. */
    fun showLatestWhatsNew() {
        scope.launch {
            if (!checkMutex.tryLock()) return@launch
            isChecking = true
            try {
                val release = GitHubReleases.fetchLatest()
                if (release.notes.isBlank()) {
                    message = UpdateMessage(
                        "What's New",
                        "The latest release doesn't have release notes."
                    )
                } else {
                    whatsNew = whatsNewInfo(release)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = UpdateMessage(
                    "Couldn't Load What's New",
                    e.message ?: "GitHub didn't respond. Check your connection and try again."
                )
            } finally {
                isChecking = false
                checkMutex.unlock()
            }
        }
    }

    fun dismissWhatsNew() {
        whatsNew = null
    }

    fun setAutomaticWhatsNew(enabled: Boolean) {
        AppSettings.setShowAutomaticWhatsNew(enabled)
        automaticWhatsNewEnabled = enabled
    }

    /** "Don't show again": stop automatic cards for this and future versions. */
    fun disableAutomaticWhatsNew() {
        setAutomaticWhatsNew(false)
        AppSettings.setLastSeenVersion(AppInfo.VERSION_NAME)
        whatsNew = null
    }

    fun dismissMessage() {
        message = null
    }

    fun dismissUpdatePrompt() {
        availableUpdate = null
    }

    /** "Later": remember this tag so the automatic check doesn't ask again. */
    fun deferUpdate() {
        availableUpdate?.let {
            AppSettings.setSkippedUpdateTag(it.tag)
        }
        availableUpdate = null
    }

    fun showMessage(
        title: String,
        body: String,
        linkLabel: String? = null,
        linkURL: String? = null
    ) {
        message = UpdateMessage(title, body, linkLabel, linkURL)
    }
}
