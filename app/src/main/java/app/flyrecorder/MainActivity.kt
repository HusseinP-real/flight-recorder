package app.flyrecorder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.flyrecorder.ui.AppRoot
import app.flyrecorder.ui.theme.FlyRecorderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The bottom dissolve handles legibility; no system scrim behind 3-button navigation.
        window.isNavigationBarContrastEnforced = false
        setContent {
            FlyRecorderTheme {
                AppRoot()
            }
        }
    }
}
