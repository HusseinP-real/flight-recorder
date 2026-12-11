package app.flyrecorder.ui.theme

import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import dev.chrisbanes.haze.blur.HazeBlurDefaults

/** The phone's current [SurfaceConditions], for Appearance to explain why Frosted is drawn solid. */
val LocalSurfaceConditions = staticCompositionLocalOf { SurfaceConditions() }

/** Contrast at or above this (0 standard, 0.5 medium, 1 high) asks for solid surfaces. */
private const val CONTRAST_SOLID_FROM = 0.25f

/**
 * Watches Battery Saver, high-contrast text and the system contrast level, and whether Haze can
 * blur on this device. Updates live while the app is open.
 */
@Composable
fun rememberSurfaceConditions(): SurfaceConditions {
    val context = LocalContext.current.applicationContext
    val power = remember { context.getSystemService(PowerManager::class.java) }
    val access = remember { context.getSystemService(AccessibilityManager::class.java) }
    val uiMode = remember { context.getSystemService(UiModeManager::class.java) }

    var powerSave by remember { mutableStateOf(power.isPowerSaveMode) }
    var highContrastText by remember { mutableStateOf(highContrastText(access)) }
    var contrast by remember { mutableStateOf(contrastLevel(uiMode)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { powerSave = power.isPowerSaveMode }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val executor = ContextCompat.getMainExecutor(context)
        val textListener = if (Build.VERSION.SDK_INT >= 36) {
            AccessibilityManager.HighContrastTextStateChangeListener { on -> highContrastText = on }
                .also { access.addHighContrastTextStateChangeListener(executor, it) }
        } else null
        val contrastListener = if (Build.VERSION.SDK_INT >= 34) {
            UiModeManager.ContrastChangeListener { c -> contrast = c }
                .also { uiMode.addContrastChangeListener(executor, it) }
        } else null
        // Values may have changed between the first read and registering.
        powerSave = power.isPowerSaveMode
        highContrastText = highContrastText(access)
        contrast = contrastLevel(uiMode)
        onDispose {
            context.unregisterReceiver(receiver)
            if (Build.VERSION.SDK_INT >= 36 && textListener != null) access.removeHighContrastTextStateChangeListener(textListener)
            if (Build.VERSION.SDK_INT >= 34 && contrastListener != null) uiMode.removeContrastChangeListener(contrastListener)
        }
    }

    return SurfaceConditions(
        powerSave = powerSave,
        highContrast = highContrastText || contrast >= CONTRAST_SOLID_FROM,
        blurSupported = HazeBlurDefaults.isBlurEnabledByDefault(),
    )
}

private fun highContrastText(access: AccessibilityManager): Boolean =
    Build.VERSION.SDK_INT >= 36 && access.isHighContrastTextEnabled

private fun contrastLevel(uiMode: UiModeManager): Float =
    if (Build.VERSION.SDK_INT >= 34) uiMode.contrast else 0f
