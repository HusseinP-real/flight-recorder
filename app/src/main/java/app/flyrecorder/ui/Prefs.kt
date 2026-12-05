package app.flyrecorder.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import app.flyrecorder.R
import app.flyrecorder.data.DistanceUnit
import app.flyrecorder.data.UserPrefs
import app.flyrecorder.data.fromKm
import java.text.NumberFormat

/** The user's Settings, provided at the root so any screen can format distances and times. */
val LocalPrefs = staticCompositionLocalOf { UserPrefs() }

/** "km" or "mi". */
@Composable
@ReadOnlyComposable
fun distanceUnitLabel(): String = stringResource(
    if (LocalPrefs.current.distance == DistanceUnit.Mi) R.string.unit_mi else R.string.unit_km,
)

/** Distance number in the chosen unit, without the unit: "1,234". */
@Composable
@ReadOnlyComposable
fun formatDistanceNumber(km: Long): String = NumberFormat.getIntegerInstance().format(LocalPrefs.current.distance.fromKm(km))

/** Distance with its unit: "1,234 km" / "767 mi". */
@Composable
@ReadOnlyComposable
fun formatDistance(km: Long): String = stringResource(R.string.distance_value, formatDistanceNumber(km), distanceUnitLabel())

@Composable
@ReadOnlyComposable
fun formatDistance(km: Int): String = formatDistance(km.toLong())
