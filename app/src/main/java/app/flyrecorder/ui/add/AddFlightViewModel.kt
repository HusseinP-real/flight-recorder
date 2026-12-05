package app.flyrecorder.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.FlightRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

enum class AddStep { Search, Manual, Details }

data class AddFlightUiState(
    val step: AddStep = AddStep.Search,
    val draft: FlightDraft = FlightDraft(),
    /** Show validation errors only after the user tried to continue. */
    val showErrors: Boolean = false,
    val saving: Boolean = false,
    /** Editing a stored flight: starts on the route step, and Back from there closes. */
    val editing: Boolean = false,
    /** False while an edited flight is still being read from the database. */
    val loaded: Boolean = true,
)

class AddFlightViewModel(
    private val repository: FlightRepository,
    private val clock: Clock,
    private val editingId: Long? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        if (editingId == null) AddFlightUiState(draft = FlightDraft(date = today()))
        else AddFlightUiState(step = AddStep.Manual, editing = true, loaded = false),
    )
    private var original: FlightEntity? = null

    init {
        if (editingId != null) viewModelScope.launch {
            val flight = repository.flight(editingId).first() ?: return@launch
            original = flight
            _state.update { it.copy(draft = flight.toDraft { code -> Airports[code] }, loaded = true) }
        }
    }
    /** Kept synchronous so text fields never see a stale value (async state drops keystrokes). */
    val state: StateFlow<AddFlightUiState> = _state.asStateFlow()

    /** Past flights matching the typed flight number, for the search step. */
    val suggestions: StateFlow<List<RouteSuggestion>> =
        combine(_state.map { it.draft.flightNumber }.distinctUntilChanged(), repository.flights) { q, flights ->
            routeSuggestions(q, flights, { Airports[it] })
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _saved = Channel<Long>(Channel.BUFFERED)
    /** Emits the new flight's id once it is stored. */
    val saved = _saved.receiveAsFlow()

    fun today(): LocalDate = LocalDate.now(clock)

    fun edit(transform: (FlightDraft) -> FlightDraft) = _state.update { it.copy(draft = transform(it.draft)) }

    fun goTo(step: AddStep) = _state.update { it.copy(step = step, showErrors = false) }

    /** Search → Manual with the typed flight number, if it's a valid code. */
    fun continueFromSearch() = _state.update {
        if (parseFlightCode(it.draft.flightNumber) != null) it.copy(step = AddStep.Manual, showErrors = false) else it
    }

    /** Use a past route: fill route + times for the chosen date and go straight to the details step. */
    fun useSuggestion(s: RouteSuggestion) = _state.update {
        val draft = it.draft.copy(date = it.draft.date ?: today()).apply(s)
        it.copy(draft = draft, step = if (draft.routeComplete()) AddStep.Details else AddStep.Manual, showErrors = false)
    }

    /** Manual → Details, if the route and times are complete. */
    fun continueFromManual() = _state.update {
        if (it.draft.routeComplete()) it.copy(step = AddStep.Details, showErrors = false) else it.copy(showErrors = true)
    }

    /** Returns false when there is no earlier step (the caller should close the screen). */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == AddStep.Search || (step == AddStep.Manual && _state.value.editing)) return false
        goTo(if (step == AddStep.Details) AddStep.Manual else AddStep.Search)
        return true
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val original = original
        if (current.editing && original == null) return
        val entity = (if (original != null) current.draft.applyTo(original, clock.instant()) else current.draft.toEntity(clock.instant()))
            ?: run {
                _state.update { it.copy(step = AddStep.Manual, showErrors = true) }
                return
            }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val id = if (original != null) entity.id.also { repository.update(entity) } else repository.add(entity)
            _saved.send(id)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                AddFlightViewModel(container.flights, container.clock)
            }
        }

        fun editFactory(id: Long) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                AddFlightViewModel(container.flights, container.clock, editingId = id)
            }
        }
    }
}
