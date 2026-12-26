package com.thomaswiebe.jellytune.platform

enum class AudioOutputSwitchResult { SYSTEM_SWITCHER, BLUETOOTH_SETTINGS, UNAVAILABLE }

expect object AudioOutputSwitcher {
    fun open(): AudioOutputSwitchResult
}
