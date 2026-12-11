package app.flyrecorder.ui.review

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.Airports
import app.flyrecorder.data.CountryShapes
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.ui.map.MapAssets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock

data class YearReviewUiState(val loading: Boolean = true, val review: YearReview? = null)

class YearReviewViewModel(
    repository: FlightRepository,
    clock: Clock,
    year: Int,
    loadCountries: () -> CountryShapes,
) : ViewModel() {
    val state: StateFlow<YearReviewUiState> = repository.flights
        .map { YearReviewUiState(loading = false, review = buildYearReview(it, year, clock.instant()) { code -> Airports[code] }) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), YearReviewUiState())

    private val _countries = MutableStateFlow<CountryShapes?>(null)
    /** Country outlines for the maps; null while they're read. */
    val countries: StateFlow<CountryShapes?> = _countries.asStateFlow()

    init {
        viewModelScope.launch { _countries.value = withContext(Dispatchers.IO) { runCatching(loadCountries).getOrNull() } }
    }

    companion object {
        fun factory(year: Int) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as Application
                val container = (app as FlyApplication).container
                YearReviewViewModel(container.flights, container.clock, year) { MapAssets.countries(app) }
            }
        }
    }
}
