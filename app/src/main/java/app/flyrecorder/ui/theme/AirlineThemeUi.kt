package app.flyrecorder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import app.flyrecorder.FlyApplication
import app.flyrecorder.ui.LocalPrefs

/** The airline's usable brand colour (null: unknown, still loading, or too grey: keep the theme). */
@Composable
fun rememberAirlineSeed(iata: String?): Int? {
    val colors = (LocalContext.current.applicationContext as FlyApplication).container.airlineColors
    val seed by produceState<Int?>(iata?.let { colors.known(it) }, iata) {
        value = iata?.let { colors.seed(it) }
    }
    return AirlineTheming.usableSeed(seed)
}

@Composable
internal fun isAppDark(): Boolean = when (LocalPrefs.current.darkMode) {
    DarkMode.Light -> false
    DarkMode.Dark -> true
    DarkMode.System -> isSystemInDarkTheme()
}

/**
 * A flight page in its airline's colours ("Flight pages" and "Whole app"). Sheets, menus and
 * dialogs opened inside inherit the same theme, so one screen never mixes two. With the setting
 * off, or a grey or unknown brand, the content keeps the current theme.
 */
@Composable
fun AirlineTheme(airlineIata: String?, content: @Composable () -> Unit) {
    val iata = AirlineTheming.pageAirline(LocalPrefs.current.airlineColours, airlineIata)
    val seed = rememberAirlineSeed(iata)
    val generated = seed?.let { AirlineScheme.generate(it, isAppDark()) }
    // Always the same tree, so the page keeps its state when the colour arrives.
    CompositionLocalProvider(LocalFlightStatusColors provides (generated?.status ?: LocalFlightStatusColors.current)) {
        MaterialTheme(
            colorScheme = generated?.colors ?: MaterialTheme.colorScheme,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}
