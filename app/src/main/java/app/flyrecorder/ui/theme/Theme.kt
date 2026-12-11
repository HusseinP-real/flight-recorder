package app.flyrecorder.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

/** Theme seeds offered in Settings. Matches the Figma theme swatches. */
enum class ThemeSeed { Wallpaper, Sky, Dusk, Aurora, RedEye }

enum class DarkMode { Light, Dark, System }

@Composable
fun FlyRecorderTheme(
    seed: ThemeSeed = ThemeSeed.Sky,
    darkMode: DarkMode = DarkMode.System,
    /** "Whole app" airline colours: the next flight's brand colour, or null for the user's theme. */
    airlineSeed: Int? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.Light -> false
        DarkMode.Dark -> true
        DarkMode.System -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colorScheme = when (seed) {
        ThemeSeed.Wallpaper ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (dark) skyDarkScheme else skyLightScheme
            }
        else -> seedScheme(seed, dark)
    }
    // TODO: harmonise status colours against the wallpaper primary at runtime.
    val airline = airlineSeed?.let { AirlineScheme.generate(it, dark) }
    val status = airline?.status ?: when (seed) {
        ThemeSeed.Wallpaper, ThemeSeed.Sky -> if (dark) skyDarkStatus else skyLightStatus
        ThemeSeed.Dusk -> if (dark) duskDarkStatus else duskLightStatus
        ThemeSeed.Aurora -> if (dark) auroraDarkStatus else auroraLightStatus
        ThemeSeed.RedEye -> if (dark) redeyeDarkStatus else redeyeLightStatus
    }

    CompositionLocalProvider(
        LocalFlightStatusColors provides status,
        LocalNumericTypography provides FlyNumericTypography,
    ) {
        // Motion comes from FlyMotion (expressive spring tokens) until Material3 1.5 is available.
        MaterialTheme(
            colorScheme = airline?.colors ?: colorScheme,
            typography = FlyTypography,
            content = content,
        )
    }
}

/** The bundled scheme for a seed (Sky for Wallpaper, whose colours come from the system). */
internal fun seedScheme(seed: ThemeSeed, dark: Boolean): ColorScheme = when (seed) {
    ThemeSeed.Wallpaper, ThemeSeed.Sky -> if (dark) skyDarkScheme else skyLightScheme
    ThemeSeed.Dusk -> if (dark) duskDarkScheme else duskLightScheme
    ThemeSeed.Aurora -> if (dark) auroraDarkScheme else auroraLightScheme
    ThemeSeed.RedEye -> if (dark) redeyeDarkScheme else redeyeLightScheme
}

/** Convenience accessors: `FlyTheme.status`, `FlyTheme.numeric`. */
object FlyTheme {
    val status: FlightStatusColors
        @Composable @ReadOnlyComposable get() = LocalFlightStatusColors.current
    val numeric: NumericTypography
        @Composable @ReadOnlyComposable get() = LocalNumericTypography.current
    val colors
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme
}
