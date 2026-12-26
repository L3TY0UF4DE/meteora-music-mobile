package com.thomaswiebe.jellytune.platform

import platform.Foundation.NSUserDefaults
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.time

actual object PlatformSettings {
    private val defaults: NSUserDefaults get() = NSUserDefaults.standardUserDefaults

    actual fun getString(key: String): String? = defaults.stringForKey(key)

    actual fun putString(key: String, value: String?) {
        if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, forKey = key)
    }

    actual fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        if (defaults.objectForKey(key) == null) defaultValue else defaults.boolForKey(key)

    actual fun putBoolean(key: String, value: Boolean) = defaults.setBool(value, forKey = key)

    actual fun getFloat(key: String, defaultValue: Float): Float =
        if (defaults.objectForKey(key) == null) defaultValue else defaults.floatForKey(key)

    actual fun putFloat(key: String, value: Float) = defaults.setFloat(value, forKey = key)

    actual fun getLong(key: String, defaultValue: Long): Long =
        if (defaults.objectForKey(key) == null) defaultValue else defaults.integerForKey(key)

    actual fun putLong(key: String, value: Long) = defaults.setInteger(value, forKey = key)

    actual fun remove(key: String) = defaults.removeObjectForKey(key)

    @OptIn(ExperimentalForeignApi::class)
    actual fun nowMillis(): Long = time(null).toLong() * 1000L
}
