package app.flyrecorder.ui.settings

import android.content.ComponentName
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import app.flyrecorder.ui.theme.AirlineColourMode
import app.flyrecorder.ui.theme.AirlineTheming
import app.flyrecorder.data.Airports
import app.flyrecorder.data.ClockFormat
import app.flyrecorder.data.AppLanguage
import app.flyrecorder.data.DistanceUnit
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.SampleFlights
import app.flyrecorder.data.SettingsRepository
import app.flyrecorder.data.backup.Backup
import app.flyrecorder.data.scan.OnDeviceModel
import app.flyrecorder.data.scan.OnDeviceModelStatus
import app.flyrecorder.data.importer.FlightyImport
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.ThemeSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate

/** Outcome of an export or restore, shown once as a toast. */
sealed interface BackupMessage {
    data class Exported(val count: Int) : BackupMessage
    data class Restored(val count: Int, val duplicates: Int) : BackupMessage
    data object NothingNew : BackupMessage
    data object NotABackup : BackupMessage
    data object TooNew : BackupMessage
    data object Failed : BackupMessage
    data class SamplesAdded(val count: Int) : BackupMessage
    data object SamplesAlreadyLoaded : BackupMessage
}

/** A backup read and ready to restore, waiting for the user to confirm. */
data class PendingRestore(val fresh: List<FlightEntity>, val duplicates: Int, val skipped: Int)

/** Writes Settings and runs backup/export; the screen reads the current preferences from LocalPrefs. */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val flights: FlightRepository,
    private val resolver: ContentResolver,
    private val clock: Clock,
    private val onDeviceModel: OnDeviceModel,
    private val packages: PackageManager,
    private val packageName: String,
) : ViewModel() {
    /** The next flight, for the airline colours preview on the Appearance page. */
    val nextFlight: StateFlow<FlightEntity?> = flights.flights
        .map { AirlineTheming.nextFlight(it, clock.instant()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setAirlineColours(v: AirlineColourMode) = viewModelScope.launch { settings.setAirlineColours(v) }
    fun setSurfaces(v: app.flyrecorder.ui.theme.SurfaceStyle) = viewModelScope.launch { settings.setSurfaces(v) }

    /** Gemini Nano on this phone, for the "On-device models" row. */
    val modelStatus: StateFlow<OnDeviceModelStatus> = onDeviceModel.status

    private val textAlias get() = ComponentName(packageName, "$packageName.ProcessTextAlias")

    /** "Add flight" in the text selection menu; the alias's enabled state is the stored value. */
    private val _selectedText = MutableStateFlow(
        packages.getComponentEnabledSetting(textAlias) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
    )
    val selectedText: StateFlow<Boolean> = _selectedText.asStateFlow()

    init {
        viewModelScope.launch { onDeviceModel.refresh() }
    }

    fun downloadModel() = onDeviceModel.download()

    fun setSelectedText(on: Boolean) {
        packages.setComponentEnabledSetting(
            textAlias,
            if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        _selectedText.value = on
    }

    fun setBoardingPassScanner(on: Boolean) = viewModelScope.launch { settings.setBoardingPassScanner(on) }

    fun setSeed(v: ThemeSeed) = viewModelScope.launch { settings.setSeed(v) }
    fun setDarkMode(v: DarkMode) = viewModelScope.launch { settings.setDarkMode(v) }
    fun setDistance(v: DistanceUnit) = viewModelScope.launch { settings.setDistance(v) }
    fun setClock(v: ClockFormat) = viewModelScope.launch { settings.setClock(v) }
    fun setLanguage(v: AppLanguage) = viewModelScope.launch { settings.setLanguage(v) }

    private val _message = MutableStateFlow<BackupMessage?>(null)
    val message: StateFlow<BackupMessage?> = _message.asStateFlow()

    private val _pending = MutableStateFlow<PendingRestore?>(null)
    val pending: StateFlow<PendingRestore?> = _pending.asStateFlow()

    fun backupFileName() = "flyrecorder-backup-${LocalDate.now(clock)}.json"
    fun csvFileName() = "flyrecorder-flights-${LocalDate.now(clock)}.csv"

    fun exportJson(uri: Uri) = write(uri) { Backup.toJson(it, clock.instant()) }

    fun exportCsv(uri: Uri) = write(uri) { list -> Backup.toCsv(list) { Airports[it] } }

    private fun write(uri: Uri, render: (List<FlightEntity>) -> String) {
        viewModelScope.launch {
            val all = flights.flights.first()
            _message.value = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.openOutputStream(uri, "wt")!!.use { it.write(render(all).toByteArray(Charsets.UTF_8)) }
                    BackupMessage.Exported(all.size)
                }.getOrDefault(BackupMessage.Failed)
            }
        }
    }

    fun readBackup(uri: Uri) {
        viewModelScope.launch {
            val existing = flights.flights.first()
            val outcome = withContext(Dispatchers.IO) {
                val text = runCatching {
                    resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull() ?: return@withContext BackupMessage.Failed
                when (val r = Backup.read(text, clock.instant())) {
                    Backup.ReadResult.NotABackup -> BackupMessage.NotABackup
                    is Backup.ReadResult.TooNew -> BackupMessage.TooNew
                    is Backup.ReadResult.Ok -> {
                        val (fresh, dupes) = FlightyImport.withoutDuplicates(r.flights, existing)
                        if (fresh.isEmpty()) BackupMessage.NothingNew else PendingRestore(fresh, dupes, r.skipped)
                    }
                }
            }
            when (outcome) {
                is PendingRestore -> _pending.value = outcome
                is BackupMessage -> _message.value = outcome
            }
        }
    }

    fun confirmRestore() {
        val p = _pending.value ?: return
        _pending.value = null
        viewModelScope.launch {
            flights.addAll(p.fresh)
            _message.value = BackupMessage.Restored(p.fresh.size, p.duplicates)
        }
    }

    fun cancelRestore() {
        _pending.value = null
    }

    fun loadSamples() {
        viewModelScope.launch {
            val fresh = SampleFlights.toAdd(flights.flights.first(), clock.instant())
            if (fresh.isNotEmpty()) flights.addAll(fresh)
            _message.value = if (fresh.isEmpty()) BackupMessage.SamplesAlreadyLoaded else BackupMessage.SamplesAdded(fresh.size)
        }
    }

    fun messageShown() {
        _message.value = null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FlyApplication
                val c = app.container
                SettingsViewModel(
                    c.settings, c.flights, app.contentResolver, c.clock,
                    c.onDeviceModel, app.packageManager, app.packageName,
                )
            }
        }
    }
}
