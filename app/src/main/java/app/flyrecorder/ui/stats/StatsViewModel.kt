package app.flyrecorder.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock

class StatsViewModel(repository: FlightRepository, private val clock: Clock) : ViewModel() {
    /** Null until the user picks a chip: then the newest year is shown. */
    private val selected = MutableStateFlow<StatsYear?>(null)

    val state: StateFlow<StatsUiState> = combine(repository.flights, selected) { flights, year ->
        buildStatsState(flights, year, clock.instant(), { Airports[it] })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun select(year: StatsYear) {
        selected.value = year
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                StatsViewModel(container.flights, container.clock)
            }
        }
    }
}
