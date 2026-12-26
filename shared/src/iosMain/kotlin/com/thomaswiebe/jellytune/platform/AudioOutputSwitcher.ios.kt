package com.thomaswiebe.jellytune.platform

actual object AudioOutputSwitcher {
    actual fun open(): AudioOutputSwitchResult = AudioOutputSwitchResult.UNAVAILABLE
}
