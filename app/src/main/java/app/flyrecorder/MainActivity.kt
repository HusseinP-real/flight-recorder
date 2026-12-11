package app.flyrecorder

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.flyrecorder.data.AppLanguage
import app.flyrecorder.data.SettingsRepository
import app.flyrecorder.ui.AppRoot
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.FlyRecorderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface IncomingImport {
    data class Image(val uri: Uri) : IncomingImport
    data class Text(val text: String) : IncomingImport
}

class MainActivity : ComponentActivity() {
    /** The language this activity was created with; a different stored one recreates it. */
    private var language = AppLanguage.System
    private var incomingImport by mutableStateOf<IncomingImport?>(null)

    override fun attachBaseContext(newBase: Context) {
        language = SettingsRepository.storedLanguage(newBase)
        super.attachBaseContext(SettingsRepository.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The bottom dissolve handles legibility; no system scrim behind 3-button navigation.
        window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) {
            handleImportIntent(intent)
        }
        val container = (application as FlyApplication).container
        val settings = container.settings
        setContent {
            // Wait for the stored settings (a few ms) so the first frame already has the right theme.
            val prefs by settings.prefs.collectAsStateWithLifecycle(initialValue = null)
            val current = prefs ?: return@setContent
            LaunchedEffect(current.language) {
                if (current.language != language) {
                    // Back to the phone's language: restore its default before rebuilding.
                    if (current.language == AppLanguage.System) java.util.Locale.setDefault(current.language.locale())
                    recreate()
                }
            }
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
            val surfaceConditions = app.flyrecorder.ui.theme.rememberSurfaceConditions()
            CompositionLocalProvider(
                LocalPrefs provides current,
                app.flyrecorder.ui.theme.LocalSurfaceConditions provides surfaceConditions,
                app.flyrecorder.ui.theme.LocalSurfaceStyle provides
                    app.flyrecorder.ui.theme.effectiveSurfaceStyle(current.surfaces, surfaceConditions),
            ) {
                // "Whole app": the next flight's airline colours everywhere.
                val flights by container.flights.flights.collectAsStateWithLifecycle(initialValue = emptyList())
                val appAirline = app.flyrecorder.ui.theme.AirlineTheming.appAirline(
                    current.airlineColours, flights, container.clock.instant(),
                )
                FlyRecorderTheme(
                    seed = current.seed,
                    darkMode = current.darkMode,
                    airlineSeed = app.flyrecorder.ui.theme.rememberAirlineSeed(appAirline),
                ) {
                    AppRoot(
                        incomingImport = incomingImport,
                        onConsumeImport = { incomingImport = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleImportIntent(intent)
    }

    private fun handleImportIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: return
                // Open the stream before returning from onCreate/onNewIntent while the temporary URI grant is active.
                val stream = runCatching { contentResolver.openInputStream(uri) }.getOrNull()
                if (stream != null) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        val dest = File(cacheDir, "import_shared_${System.currentTimeMillis()}.img")
                        cacheDir.listFiles { _, name -> name.startsWith("import_shared_") }?.forEach { it.delete() }
                        val copied = runCatching {
                            stream.use { input -> dest.outputStream().use { input.copyTo(it) } }
                            true
                        }.getOrDefault(false)
                        if (copied) {
                            withContext(Dispatchers.Main) {
                                incomingImport = IncomingImport.Image(Uri.fromFile(dest))
                            }
                        }
                    }
                } else {
                    incomingImport = IncomingImport.Image(uri)
                }
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()
                if (!text.isNullOrEmpty()) {
                    incomingImport = IncomingImport.Text(text)
                }
            }
        }
    }
}
