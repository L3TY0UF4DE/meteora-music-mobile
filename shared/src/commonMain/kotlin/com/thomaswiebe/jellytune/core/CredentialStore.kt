package com.thomaswiebe.jellytune.core

/** Platform-secure storage for the session JSON. Android uses Keystore; iOS uses Keychain. */
expect object CredentialStore {
    fun load(): String?
    fun save(json: String)
    fun delete()
}
