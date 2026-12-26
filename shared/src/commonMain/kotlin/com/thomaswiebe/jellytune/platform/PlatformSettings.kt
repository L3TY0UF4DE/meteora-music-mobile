package com.thomaswiebe.jellytune.platform

/** Minimal multiplatform preference backend used by AppSettings. */
expect object PlatformSettings {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)

    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)

    fun getFloat(key: String, defaultValue: Float): Float
    fun putFloat(key: String, value: Float)

    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)

    fun remove(key: String)
    fun nowMillis(): Long
}
