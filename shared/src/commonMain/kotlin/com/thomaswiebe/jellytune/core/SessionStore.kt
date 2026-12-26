package com.thomaswiebe.jellytune.core

import com.thomaswiebe.jellytune.data.JellyfinClient
import com.thomaswiebe.jellytune.data.JellyfinSession
import com.thomaswiebe.jellytune.platform.PlatformSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Shared session state. Mirrors the Android singleton but without Context:
 * persistence goes through PlatformSettings so iOS can use NSUserDefaults.
 */
object SessionStore {
    private const val KEY_DEVICE_ID = "meteora.music.deviceID"
    private const val KEY_SESSION = "meteora.session.json"
    private val json = Json { ignoreUnknownKeys = true }

    val deviceID: String = PlatformSettings.getString(KEY_DEVICE_ID) ?: generateDeviceID().also {
        PlatformSettings.putString(KEY_DEVICE_ID, it)
    }

    private val _session = MutableStateFlow<JellyfinSession?>(null)
    val session: StateFlow<JellyfinSession?> = _session.asStateFlow()

    init {
        val raw = CredentialStore.load() ?: PlatformSettings.getString(KEY_SESSION)?.also { legacy ->
            // One-time migration from the pre-Keychain Beta builds.
            CredentialStore.save(legacy)
            PlatformSettings.remove(KEY_SESSION)
        }
        _session.value = raw?.let { stored ->
            runCatching { json.decodeFromString<JellyfinSession>(stored) }.getOrNull()
        }
    }

    val isAuthenticated: Boolean
        get() = _session.value != null

    fun signIn(newSession: JellyfinSession) {
        _session.value = newSession
        CredentialStore.save(json.encodeToString(newSession))
    }

    fun signOut() {
        _session.value = null
        CredentialStore.delete()
    }

    suspend fun refreshServerInfo() {
        val current = _session.value ?: return
        val client = client() ?: return
        val info = runCatching { client.serverInfo() }.getOrNull() ?: return
        var updated = current
        if (!info.serverName.isNullOrEmpty()) updated = updated.copy(serverName = info.serverName)
        if (!info.version.isNullOrEmpty()) updated = updated.copy(serverVersion = info.version)
        if (updated != current) signIn(updated)
    }

    fun client(): JellyfinClient? {
        val current = _session.value ?: return null
        return JellyfinClient(
            baseURL = current.serverURL,
            token = current.accessToken,
            deviceID = current.deviceID
        )
    }

    private fun generateDeviceID(): String {
        val bytes = Random.nextBytes(16)
        val hex = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
    }
}
