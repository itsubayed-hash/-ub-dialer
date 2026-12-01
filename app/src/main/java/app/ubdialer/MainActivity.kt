package app.ubdialer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.ubdialer.core.NumberUtils
import app.ubdialer.ui.LocalContainer
import app.ubdialer.ui.nav.UbNavHost
import app.ubdialer.ui.theme.UbTheme
import app.ubdialer.core.ThemeMode
import androidx.compose.material3.MaterialTheme

class MainActivity : ComponentActivity() {

    private var dialNumber by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        dialNumber = numberFrom(intent)
        val container = (application as UbApp).container
        setContent {
            val settings by container.settings.settings.collectAsState(initial = app.ubdialer.data.settings.AppSettings())
            UbTheme(settings.themeMode) {
                CompositionLocalProvider(LocalContainer provides container) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        UbNavHost(container, dialNumber) { dialNumber = null }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dialNumber = numberFrom(intent)
    }

    /** Handles ACTION_DIAL / VIEW with or without a tel: number. Only fills the keypad; the user presses call. */
    private fun numberFrom(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action != Intent.ACTION_DIAL && intent.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        if (uri.scheme != "tel") return null
        return NumberUtils.cleanDialString(android.net.Uri.decode(uri.schemeSpecificPart.orEmpty())).ifEmpty { null }
    }
}
