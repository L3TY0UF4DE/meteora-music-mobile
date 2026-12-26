import androidx.compose.runtime.Composable
import com.thomaswiebe.jellytune.core.DebugLogin
import com.thomaswiebe.jellytune.ui.MeteoraBetaApp

@Composable
fun App(debugLogin: DebugLogin? = null) {
    MeteoraBetaApp(debugLogin)
}

expect fun getPlatformName(): String
