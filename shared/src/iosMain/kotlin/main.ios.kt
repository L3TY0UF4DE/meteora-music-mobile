import androidx.compose.ui.window.ComposeUIViewController
import com.thomaswiebe.jellytune.core.DebugLogin
import com.thomaswiebe.jellytune.player.attachIosPlaybackEngine
import platform.Foundation.NSProcessInfo

actual fun getPlatformName(): String = "iOS"

fun MainViewController() = run {
    // Bind the AVPlayer-backed engine before Compose can emit any playback controls.
    attachIosPlaybackEngine()
    val env = NSProcessInfo.processInfo.environment
    val server = env["METEORA_SERVER"] as? String
    val user = env["METEORA_USER"] as? String
    val pass = env["METEORA_PASS"] as? String
    val debugLogin = if (server != null && user != null && pass != null) {
        DebugLogin(server, user, pass)
    } else null
    ComposeUIViewController { App(debugLogin) }
}
