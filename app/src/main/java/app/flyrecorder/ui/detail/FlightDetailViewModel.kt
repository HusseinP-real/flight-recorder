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
import app.flyrecorder.data.ClockFormat
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.timeSkeleton
import app.flyrecorder.ui.FlightDetailRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.util.Locale

class FlightDetailViewModel(
    private val flightId: Long,
    private val repository: FlightRepository,
    clock: Clock,
    formats: Flow<DetailFormats>,
) : ViewModel() {
    val state: StateFlow<DetailUiState> = combine(repository.flight(flightId), repository.flights, formats) { flight, all, f ->
        buildDetailState(flight, all, clock.instant(), clock.zone, f)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    private val _deleted = Channel<Unit>(Channel.CONFLATED)
    /** Emits once the flight is gone, so the screen can close. */
    val deleted = _deleted.receiveAsFlow()

    fun delete() {
        viewModelScope.launch {
            repository.flight(flightId).first()?.let { repository.delete(it) }
            _deleted.send(Unit)
        }
    }

    companion object {
        fun formats(locale: Locale = Locale.getDefault(), clock: ClockFormat = ClockFormat.H24): DetailFormats {
            fun skeleton(s: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, s), locale)
            return DetailFormats(
                date = skeleton("EEEdMMM"),
                fullDate = skeleton("dMMMyyyy"),
                time = skeleton(clock.timeSkeleton()),
            )
        }

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                val route = createSavedStateHandle().toRoute<FlightDetailRoute>()
                FlightDetailViewModel(route.id, container.flights, container.clock, container.settings.prefs.map { it.clock to it.language }.distinctUntilChanged().map { (clock, lang) -> formats(lang.locale(), clock) })
            }
        }

        /** For screens that show one flight under another route (Share). */
        fun factory(id: Long) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                FlightDetailViewModel(id, container.flights, container.clock, container.settings.prefs.map { it.clock to it.language }.distinctUntilChanged().map { (clock, lang) -> formats(lang.locale(), clock) })
            }
        }
    }
}
