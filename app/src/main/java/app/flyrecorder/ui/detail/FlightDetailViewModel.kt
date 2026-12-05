package app.flyrecorder.ui.detail

import android.text.format.DateFormat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.ui.FlightDetailRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.util.Locale

class FlightDetailViewModel(
    flightId: Long,
    repository: FlightRepository,
    clock: Clock,
    formats: DetailFormats,
) : ViewModel() {
    val state: StateFlow<DetailUiState> = combine(repository.flight(flightId), repository.flights) { flight, all ->
        buildDetailState(flight, all, clock.instant(), clock.zone, formats)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    companion object {
        fun formats(locale: Locale = Locale.getDefault()): DetailFormats {
            fun skeleton(s: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, s), locale)
            return DetailFormats(
                date = skeleton("EEEdMMM"),
                fullDate = skeleton("dMMMyyyy"),
                time = skeleton("HHmm"),
            )
        }

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                val route = createSavedStateHandle().toRoute<FlightDetailRoute>()
                FlightDetailViewModel(route.id, container.flights, container.clock, formats())
            }
        }
    }
}
