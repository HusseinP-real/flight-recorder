package app.flyrecorder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import app.flyrecorder.ui.theme.DarkMode
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.flyrecorder.ui.AppRoot
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.theme.FlyRecorderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The bottom dissolve handles legibility; no system scrim behind 3-button navigation.
        window.isNavigationBarContrastEnforced = false
        val settings = (application as FlyApplication).container.settings
        setContent {
            // Wait for the stored settings (a few ms) so the first frame already has the right theme.
            val prefs by settings.prefs.collectAsStateWithLifecycle(initialValue = null)
            val current = prefs ?: return@setContent
            val dark = when (current.darkMode) {
                DarkMode.Light -> false
                DarkMode.Dark -> true
                DarkMode.System -> isSystemInDarkTheme()
            }
            // Status/navigation bar icons follow the app's light/dark setting, not just the system's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                window.isNavigationBarContrastEnforced = false
                onDispose {}
            }
            CompositionLocalProvider(LocalPrefs provides current) {
                FlyRecorderTheme(seed = current.seed, darkMode = current.darkMode) {
                    AppRoot()
                }
            }
        }
    }
}
