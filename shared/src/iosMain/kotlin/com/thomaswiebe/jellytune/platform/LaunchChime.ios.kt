@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package com.thomaswiebe.jellytune.platform

import meteoramusicmobile.shared.generated.resources.Res
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.setActive
import platform.Foundation.NSURL

private var launchChimePlayer: AVAudioPlayer? = null

actual fun playLaunchChime() {
    stopLaunchChime()
    val url = NSURL.URLWithString(Res.getUri("files/meteora_startup.wav")) ?: return
    try {
        AVAudioSession.sharedInstance().setActive(true, null)
        val player = AVAudioPlayer(contentsOfURL = url, error = null)
        player.volume = 0.84f
        player.prepareToPlay()
        player.play()
        launchChimePlayer = player
    } catch (_: Throwable) {
        // A missing or unplayable launch sound must never block startup.
    }
}

actual fun stopLaunchChime() {
    launchChimePlayer?.stop()
    launchChimePlayer = null
}
