package app.flyrecorder.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Flight-status colours that are not part of the M3 ColorScheme.
 * Fixed hues harmonised toward the active theme's primary (see design/tokens/gen-colors.mjs).
 * Cancelled / diverted uses colorScheme.error*; boarding uses primary; en route uses primaryContainer.
 */
@Immutable
data class FlightStatusColors(
    val onTimeAccent: Color,
    val onTimeOnAccent: Color,
    val onTimeContainer: Color,
    val onTimeOnContainer: Color,
    val delayedAccent: Color,
    val delayedOnAccent: Color,
    val delayedContainer: Color,
    val delayedOnContainer: Color,
)

val LocalFlightStatusColors = staticCompositionLocalOf { skyLightStatus }
