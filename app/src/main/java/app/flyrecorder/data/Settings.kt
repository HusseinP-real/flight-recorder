package app.flyrecorder.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.flyrecorder.data.online.OnlineAiPrefs
import app.flyrecorder.data.online.OnlineMode
import app.flyrecorder.data.online.OnlineProvider
import app.flyrecorder.ui.theme.AirlineColourMode
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.SurfaceStyle
import app.flyrecorder.ui.theme.ThemeSeed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToLong
import java.util.Locale

enum class DistanceUnit { Km, Mi }

enum class ClockFormat { H24, H12 }

/** How land is drawn on the Map tab: a dotted grid, or filled countries with borders. */
enum class MapStyle { Dots, Countries }

/** App language. [System] follows the phone's language. */
enum class AppLanguage(val tag: String?) {
    System(null), English("en-AU"), Chinese("zh-CN");

    /** The locale to format dates and numbers with. */
    fun locale(): Locale = tag?.let(Locale::forLanguageTag)
        ?: android.content.res.Resources.getSystem().configuration.locales[0]
}

/** User preferences from Settings. Defaults match an Australian English user. */
data class UserPrefs(
    val seed: ThemeSeed = ThemeSeed.Sky,
    val darkMode: DarkMode = DarkMode.System,
    /** Settings → Appearance → Airline colours. */
    val airlineColours: AirlineColourMode = AirlineColourMode.Off,
    /** Settings → Appearance → Surfaces: solid tonal layers or frosted glass on bars and sheets. */
    val surfaces: SurfaceStyle = SurfaceStyle.Solid,
    val distance: DistanceUnit = DistanceUnit.Km,
    val clock: ClockFormat = ClockFormat.H24,
    val language: AppLanguage = AppLanguage.System,
    val mapStyle: MapStyle = MapStyle.Dots,
    /** Show the "Boarding pass" camera entry in Add flight. */
    val boardingPassScanner: Boolean = true,
    /** Online AI with the user's own key (the key itself is in KeyVault). */
    val onlineAi: OnlineAiPrefs = OnlineAiPrefs(),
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
        val airlineColours = stringPreferencesKey("airline_colours")
        val dark = stringPreferencesKey("dark_mode")
        val surfaces = stringPreferencesKey("surfaces")
        val distance = stringPreferencesKey("distance_unit")
        val clock = stringPreferencesKey("clock_format")
        val language = stringPreferencesKey("language")
        val mapStyle = stringPreferencesKey("map_style")
        val boardingPassScanner = booleanPreferencesKey("boarding_pass_scanner")
        val onlineEnabled = booleanPreferencesKey("online_ai_enabled")
        val onlineMode = stringPreferencesKey("online_ai_mode")
        val onlineProvider = stringPreferencesKey("online_ai_provider")
        val onlineBaseUrl = stringPreferencesKey("online_ai_base_url")
        fun onlineModel(p: OnlineProvider) = stringPreferencesKey("online_ai_model_${p.name}")
    }

    val prefs: Flow<UserPrefs> = store.data.map { p ->
        val d = UserPrefs()
        UserPrefs(
            seed = enumOr(p[Keys.seed], d.seed),
            darkMode = enumOr(p[Keys.dark], d.darkMode),
            airlineColours = enumOr(p[Keys.airlineColours], d.airlineColours),
            surfaces = enumOr(p[Keys.surfaces], d.surfaces),
            distance = enumOr(p[Keys.distance], d.distance),
            clock = enumOr(p[Keys.clock], d.clock),
            language = enumOr(p[Keys.language], d.language),
            mapStyle = enumOr(p[Keys.mapStyle], d.mapStyle),
            boardingPassScanner = p[Keys.boardingPassScanner] ?: d.boardingPassScanner,
            onlineAi = OnlineAiPrefs(
                enabled = p[Keys.onlineEnabled] ?: false,
                mode = enumOr(p[Keys.onlineMode], OnlineMode.WhenNeeded),
                provider = enumOr(p[Keys.onlineProvider], OnlineProvider.Claude),
                models = OnlineProvider.entries.mapNotNull { pr -> p[Keys.onlineModel(pr)]?.let { pr to it } }.toMap(),
                customBaseUrl = p[Keys.onlineBaseUrl].orEmpty(),
            ),
        )
    }

    suspend fun setSeed(v: ThemeSeed) = store.edit { it[Keys.seed] = v.name }
    suspend fun setAirlineColours(v: AirlineColourMode) = store.edit { it[Keys.airlineColours] = v.name }
    suspend fun setSurfaces(v: SurfaceStyle) = store.edit { it[Keys.surfaces] = v.name }
    suspend fun setDarkMode(v: DarkMode) = store.edit { it[Keys.dark] = v.name }
    suspend fun setDistance(v: DistanceUnit) = store.edit { it[Keys.distance] = v.name }
    suspend fun setClock(v: ClockFormat) = store.edit { it[Keys.clock] = v.name }
    suspend fun setMapStyle(v: MapStyle) = store.edit { it[Keys.mapStyle] = v.name }
    suspend fun setBoardingPassScanner(v: Boolean) = store.edit { it[Keys.boardingPassScanner] = v }
    suspend fun setOnlineEnabled(v: Boolean) = store.edit { it[Keys.onlineEnabled] = v }
    suspend fun setOnlineMode(v: OnlineMode) = store.edit { it[Keys.onlineMode] = v.name }
    suspend fun setOnlineProvider(v: OnlineProvider) = store.edit { it[Keys.onlineProvider] = v.name }
    suspend fun setOnlineModel(p: OnlineProvider, model: String) = store.edit {
        if (model.isBlank()) it.remove(Keys.onlineModel(p)) else it[Keys.onlineModel(p)] = model.trim()
    }
    suspend fun setOnlineBaseUrl(v: String) = store.edit { it[Keys.onlineBaseUrl] = v.trim() }

    suspend fun setLanguage(v: AppLanguage) {
        // Mirrored to SharedPreferences: the activity needs it synchronously, before its first frame.
        languagePrefs.edit().putString(LANGUAGE_KEY, v.name).commit()
        store.edit { it[Keys.language] = v.name }
    }

    private val languagePrefs = context.applicationContext.getSharedPreferences(LANGUAGE_FILE, Context.MODE_PRIVATE)

    companion object {
        private const val LANGUAGE_FILE = "language"
        private const val LANGUAGE_KEY = "language"

        /** The stored language, read synchronously (for Activity.attachBaseContext). */
        fun storedLanguage(context: Context): AppLanguage = enumOr(
            context.getSharedPreferences(LANGUAGE_FILE, Context.MODE_PRIVATE).getString(LANGUAGE_KEY, null),
            AppLanguage.System,
        )

        /** [base] with the stored language applied; unchanged when following the system. */
        fun localized(base: Context): Context {
            val tag = storedLanguage(base).tag ?: return base
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = android.content.res.Configuration(base.resources.configuration)
            config.setLocale(locale)
            return base.createConfigurationContext(config)
        }
    }
}
