package app.flyrecorder.ui.map

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.CountryShapes
import app.flyrecorder.data.LandMask
import app.flyrecorder.data.MapStyle
import app.flyrecorder.ui.stats.StatsYear
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock

class MapViewModel(
    repository: FlightRepository,
    private val clock: Clock,
    private val loadLand: () -> LandMask,
    private val loadCountries: () -> CountryShapes,
    private val setStyle: suspend (MapStyle) -> Unit,
) : ViewModel() {
    private val selected = MutableStateFlow<StatsYear?>(null)

    val state: StateFlow<MapUiState> = combine(repository.flights, selected) { flights, year ->
        buildMapState(flights, year, clock.instant()) { Airports[it] }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapUiState())

    private val _land = MutableStateFlow(cachedLand)
    /** The world outline; null for the moment it takes to read the asset the first time. */
    val land: StateFlow<LandMask?> = _land.asStateFlow()

    init {
        if (cachedLand == null) viewModelScope.launch {
            val mask = withContext(Dispatchers.IO) { runCatching(loadLand).getOrNull() }
            cachedLand = mask
            _land.value = mask
        }
    }

    private val _countries = MutableStateFlow(cachedCountries)
    /** Country outlines for the "countries" style; read the first time that style is shown. */
    val countries: StateFlow<CountryShapes?> = _countries.asStateFlow()

    fun select(year: StatsYear) {
        selected.value = year
    }

    fun setMapStyle(style: MapStyle) {
        viewModelScope.launch { setStyle(style) }
    }

    fun loadCountriesIfNeeded() {
        if (_countries.value != null || loadingCountries) return
        loadingCountries = true
        viewModelScope.launch {
            val shapes = withContext(Dispatchers.IO) { runCatching(loadCountries).getOrNull() }
            cachedCountries = shapes
            _countries.value = shapes
            loadingCountries = false
        }
    }

    private var loadingCountries = false

    companion object {
        @Volatile private var cachedLand: LandMask? = null
        @Volatile private var cachedCountries: CountryShapes? = null

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as Application
                val container = (app as FlyApplication).container
                MapViewModel(
                    container.flights,
                    container.clock,
                    loadLand = { LandMask.read(app.assets.open("land.bin")) },
                    loadCountries = { CountryShapes.read(app.assets.open("countries.bin")) },
                    setStyle = container.settings::setMapStyle,
                )
            }
        }
    }
}
