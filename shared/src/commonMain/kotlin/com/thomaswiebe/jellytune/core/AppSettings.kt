package com.thomaswiebe.jellytune.core

import com.thomaswiebe.jellytune.platform.PlatformSettings

/** Shared settings contract, matching the Android key names and defaults. */
object AppSettings {
    const val KEY_AUTO_OPEN_PLAYER = "meteora.autoOpenNowPlaying"
    const val KEY_SHOW_AUDIO_DETAILS = "meteora.showAudioDetails"
    const val KEY_HAS_SEEN_HOLIDAY_MESSAGE = "meteora.hasSeenHolidayMessage2026"
    const val KEY_SKIP_SPLASH = "meteora.skipLaunchSplash"
    const val KEY_AUTOMATIC_WHATS_NEW = "meteora.automaticWhatsNew"
    const val KEY_CIRCLE_PLAY_BUTTON = "meteora.circlePlayPauseButton"
    const val KEY_LAST_SEEN_VERSION = "meteora.lastSeenVersion"
    const val KEY_LAST_UPDATE_CHECK = "meteora.lastAutomaticUpdateCheck"
    const val KEY_SKIPPED_UPDATE_TAG = "meteora.skippedUpdateTag"
    const val KEY_PLAYER_VOLUME = "meteora.playerVolume"

    fun shouldAutoOpenPlayer(): Boolean = PlatformSettings.getBoolean(KEY_AUTO_OPEN_PLAYER, true)
    fun setAutoOpenPlayer(value: Boolean) = PlatformSettings.putBoolean(KEY_AUTO_OPEN_PLAYER, value)

    fun shouldShowAudioDetails(): Boolean = PlatformSettings.getBoolean(KEY_SHOW_AUDIO_DETAILS, true)
    fun setShowAudioDetails(value: Boolean) = PlatformSettings.putBoolean(KEY_SHOW_AUDIO_DETAILS, value)

    fun hasSeenHolidayMessage(): Boolean = PlatformSettings.getBoolean(KEY_HAS_SEEN_HOLIDAY_MESSAGE, false)
    fun markHolidayMessageSeen() = PlatformSettings.putBoolean(KEY_HAS_SEEN_HOLIDAY_MESSAGE, true)

    fun shouldSkipSplash(): Boolean = PlatformSettings.getBoolean(KEY_SKIP_SPLASH, false)
    fun setSkipSplash(value: Boolean) = PlatformSettings.putBoolean(KEY_SKIP_SPLASH, value)

    fun shouldShowAutomaticWhatsNew(): Boolean =
        PlatformSettings.getBoolean(KEY_AUTOMATIC_WHATS_NEW, true)
    fun setShowAutomaticWhatsNew(value: Boolean) =
        PlatformSettings.putBoolean(KEY_AUTOMATIC_WHATS_NEW, value)

    fun useCirclePlayPauseButton(): Boolean =
        PlatformSettings.getBoolean(KEY_CIRCLE_PLAY_BUTTON, false)
    fun setCirclePlayPauseButton(value: Boolean) =
        PlatformSettings.putBoolean(KEY_CIRCLE_PLAY_BUTTON, value)

    fun playerVolume(): Float = PlatformSettings.getFloat(KEY_PLAYER_VOLUME, 1f).coerceIn(0f, 1f)
    fun setPlayerVolume(value: Float) =
        PlatformSettings.putFloat(KEY_PLAYER_VOLUME, value.coerceIn(0f, 1f))

    fun lastSeenVersion(): String? = PlatformSettings.getString(KEY_LAST_SEEN_VERSION)
    fun setLastSeenVersion(version: String) = PlatformSettings.putString(KEY_LAST_SEEN_VERSION, version)

    fun lastAutomaticUpdateCheck(): Long =
        PlatformSettings.getLong(KEY_LAST_UPDATE_CHECK, 0L)
    fun setLastAutomaticUpdateCheck(atMillis: Long) =
        PlatformSettings.putLong(KEY_LAST_UPDATE_CHECK, atMillis)

    fun skippedUpdateTag(): String? = PlatformSettings.getString(KEY_SKIPPED_UPDATE_TAG)
    fun setSkippedUpdateTag(tag: String) = PlatformSettings.putString(KEY_SKIPPED_UPDATE_TAG, tag)

    private fun librarySelectionKey(userID: String, serverURL: String): String =
        "meteora.selectedLibrary.$userID@$serverURL"

    fun selectedLibrary(userID: String, serverURL: String): String? =
        PlatformSettings.getString(librarySelectionKey(userID, serverURL))

    fun setSelectedLibrary(userID: String, serverURL: String, libraryID: String?) =
        PlatformSettings.putString(librarySelectionKey(userID, serverURL), libraryID)
}
