package app.flyrecorder.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.ThemeSeed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToLong

enum class DistanceUnit { Km, Mi }

enum class ClockFormat { H24, H12 }

/** User preferences from Settings. Defaults match an Australian English user. */
data class UserPrefs(
    val seed: ThemeSeed = ThemeSeed.Sky,
    val darkMode: DarkMode = DarkMode.System,
    val distance: DistanceUnit = DistanceUnit.Km,
    val clock: ClockFormat = ClockFormat.H24,
)

const val KM_PER_MILE = 1.609344

/** [km] in the chosen unit, rounded to a whole number. */
fun DistanceUnit.fromKm(km: Long): Long = when (this) {
    DistanceUnit.Km -> km
    DistanceUnit.Mi -> (km / KM_PER_MILE).roundToLong()
}

fun DistanceUnit.fromKm(km: Double): Double = when (this) {
    DistanceUnit.Km -> km
    DistanceUnit.Mi -> km / KM_PER_MILE
}

/** Date-time skeleton for a clock time ("HHmm" → 18:35, "hmma" → 6:35 pm). */
fun ClockFormat.timeSkeleton(): String = if (this == ClockFormat.H24) "HHmm" else "hmma"

/** Reads stored values leniently: an unknown or missing name falls back to the default. */
internal inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    private object Keys {
        val seed = stringPreferencesKey("theme_seed")
        val dark = stringPreferencesKey("dark_mode")
        val distance = stringPreferencesKey("distance_unit")
        val clock = stringPreferencesKey("clock_format")
    }

    val prefs: Flow<UserPrefs> = store.data.map { p ->
        val d = UserPrefs()
        UserPrefs(
            seed = enumOr(p[Keys.seed], d.seed),
            darkMode = enumOr(p[Keys.dark], d.darkMode),
            distance = enumOr(p[Keys.distance], d.distance),
            clock = enumOr(p[Keys.clock], d.clock),
        )
    }

    suspend fun setSeed(v: ThemeSeed) = store.edit { it[Keys.seed] = v.name }
    suspend fun setDarkMode(v: DarkMode) = store.edit { it[Keys.dark] = v.name }
    suspend fun setDistance(v: DistanceUnit) = store.edit { it[Keys.distance] = v.name }
    suspend fun setClock(v: ClockFormat) = store.edit { it[Keys.clock] = v.name }
}
