package app.flyrecorder

import android.app.Application
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.FlyDatabase
import app.flyrecorder.data.SampleFlights
import app.flyrecorder.data.SettingsRepository
import app.flyrecorder.data.lookup.FlightLookup
import app.flyrecorder.data.scan.FlightScanner
import app.flyrecorder.data.scan.OnDeviceModel
import app.flyrecorder.data.brand.AirlineColors
import app.flyrecorder.data.online.KeyVault
import app.flyrecorder.data.online.OnlinePolicy
import app.flyrecorder.data.online.OnlineReader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock

/** Manual dependency container; small enough that a DI framework isn't worth it yet. */
class AppContainer(app: Application) {
    val clock: Clock = Clock.systemDefaultZone()
    val database: FlyDatabase = FlyDatabase.create(app)
    val flights = FlightRepository(database.flightDao())
    val settings = SettingsRepository(app)
    val lookup = FlightLookup(BuildConfig.AVIATIONSTACK_KEY)
    val onDeviceModel = OnDeviceModel(clock)
    val keyVault = KeyVault(app)
    val airlineColors = AirlineColors(app)
    val onlineReader = OnlineReader()
    val scanner = FlightScanner(app, lookup, clock, onDeviceModel, onlineReader) {
        settings.prefs.first().onlineAi.let { p -> OnlinePolicy.configFor(p, keyVault.get(p.provider)) }
    }
}

class FlyApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Airports.install { assets.open("airports.tsv") }
        appScope.launch { Airports["SYD"] } // warm the index off the main thread
        container = AppContainer(this)
        if (BuildConfig.DEBUG) {
            appScope.launch { container.flights.seedIfEmpty { SampleFlights.create(container.clock.instant()) } }
        }
    }
}
