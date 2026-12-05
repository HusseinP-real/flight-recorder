package app.flyrecorder.ui.home

import android.text.format.DateFormat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.ClockFormat
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.timeSkeleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.util.Locale

class HomeViewModel(
    repository: FlightRepository,
    private val clock: Clock,
    formats: Flow<HomeFormats>,
) : ViewModel() {
    private val selected = MutableStateFlow<HomeFilter>(HomeFilter.All)

    val state: StateFlow<HomeUiState> = combine(repository.flights, selected, formats) { flights, filter, f ->
        buildHomeState(flights, filter, clock.instant(), clock.zone, f)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun select(filter: HomeFilter) {
        selected.value = filter
    }

    companion object {
        fun formats(locale: Locale = Locale.getDefault(), clock: ClockFormat = ClockFormat.H24): HomeFormats {
            fun skeleton(s: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, s), locale)
            return HomeFormats(
                date = skeleton("EEEdMMM"),
                day = DateTimeFormatter.ofPattern("dd", locale),
                month = DateTimeFormatter.ofPattern("LLL", locale),
                time = skeleton(clock.timeSkeleton()),
                weekdayTime = skeleton("EEE" + clock.timeSkeleton()),
            )
        }

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                HomeViewModel(container.flights, container.clock, container.settings.prefs.map { it.clock to it.language }.distinctUntilChanged().map { (clock, lang) -> formats(lang.locale(), clock) })
            }
        }
    }
}
