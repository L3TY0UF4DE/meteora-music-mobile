package com.thomaswiebe.jellytune.core

import com.russhwolf.settings.KeychainSettings

actual object CredentialStore {
    private val settings = KeychainSettings(service = "com.thomaswiebe.jellytune.beta.session")

    actual fun load(): String? = settings.getStringOrNull("session")
    actual fun save(json: String) {
        settings.putString("session", json)
    }
    actual fun delete() {
        settings.remove("session")
    }
}
