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
import app.flyrecorder.data.lookup.FlightLookup
import app.flyrecorder.data.lookup.LookupLeg
import app.flyrecorder.data.lookup.LookupResult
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

/** The online flight lookup on the search step. */
sealed interface LookupUi {
    data object Idle : LookupUi
    data object Loading : LookupUi
    /** Several legs fly under this number (QF1: SYD–SIN, SIN–LHR): the user picks one. */
    data class Choose(val legs: List<RouteSuggestion>) : LookupUi
    /** Nothing found, or the lookup failed: Continue goes on to manual entry. */
    data object NotFound : LookupUi
    data object Failed : LookupUi
}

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
    val lookup: LookupUi = LookupUi.Idle,
)

class AddFlightViewModel(
    private val repository: FlightRepository,
    private val clock: Clock,
    private val editingId: Long? = null,
    private val lookup: FlightLookup? = null,
    initialDraft: FlightDraft? = null,
    private val prefilled: Boolean = false,
    private val commitOnly: Boolean = false,
) : ViewModel() {
    val lookupAvailable: Boolean get() = lookup?.configured == true
    private var lookupLegs: List<LookupLeg> = emptyList()
    private val _state = MutableStateFlow(
        when {
            editingId != null -> AddFlightUiState(step = AddStep.Manual, editing = true, loaded = false)
            initialDraft != null -> AddFlightUiState(
                step = AddStep.Manual,
                draft = if (initialDraft.date == null) initialDraft.copy(date = LocalDate.now(clock)) else initialDraft,
                editing = commitOnly,
                loaded = true,
            )
            else -> AddFlightUiState(draft = FlightDraft(date = today()))
        },
    )
    private var original: FlightEntity? = null

    private val _committedDraft = Channel<FlightDraft>(Channel.BUFFERED)
    /** Emits the validated draft when [commitOnly] is true (editing a scan candidate). */
    val committedDraft = _committedDraft.receiveAsFlow()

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

    fun edit(transform: (FlightDraft) -> FlightDraft) = _state.update {
        val draft = transform(it.draft)
        // A new flight number or date needs a new lookup.
        val reset = draft.flightNumber != it.draft.flightNumber || draft.date != it.draft.date
        it.copy(draft = draft, lookup = if (reset) LookupUi.Idle else it.lookup)
    }

    fun goTo(step: AddStep) = _state.update { it.copy(step = step, showErrors = false) }

    /**
     * Search → look the flight up online and fill the route and times; with no result (or no
     * lookup), on to Manual with the typed flight number.
     */
    fun continueFromSearch() {
        val current = _state.value
        val code = parseFlightCode(current.draft.flightNumber) ?: return
        val lookup = lookup
        if (lookup == null || !lookup.configured || current.lookup != LookupUi.Idle) {
            if (current.lookup != LookupUi.Loading) _state.update { it.copy(step = AddStep.Manual, showErrors = false) }
            return
        }
        val date = current.draft.date ?: today()
        _state.update { it.copy(lookup = LookupUi.Loading) }
        viewModelScope.launch {
            val result = lookup.find(code.airline + code.number, date)
            // The user may have changed the number while we waited.
            if (_state.value.lookup != LookupUi.Loading) return@launch
            val legs = (result as? LookupResult.Found)?.legs.orEmpty()
                .filter { Airports[it.from] != null && Airports[it.to] != null }
            lookupLegs = legs
            when {
                legs.size == 1 -> useLeg(0)
                legs.size > 1 -> _state.update { it.copy(lookup = LookupUi.Choose(legs.map { l -> l.toSuggestion(code) })) }
                result is LookupResult.Failed -> _state.update { it.copy(lookup = LookupUi.Failed) }
                else -> _state.update { it.copy(lookup = LookupUi.NotFound) }
            }
        }
    }

    /** Fill the form from a looked-up leg and show it on the route step to check. */
    fun useLeg(index: Int) {
        val leg = lookupLegs.getOrNull(index) ?: return
        _state.update {
            val d = it.draft
            it.copy(
                draft = d.copy(
                    date = leg.departure.toLocalDate(),
                    from = Airports[leg.from],
                    to = Airports[leg.to],
                    departure = leg.departure.toLocalTime(),
                    arrival = leg.arrival.toLocalTime(),
                    departureTerminal = leg.departureTerminal ?: d.departureTerminal,
                    arrivalTerminal = leg.arrivalTerminal ?: d.arrivalTerminal,
                    gate = leg.gate ?: d.gate,
                    registration = leg.registration ?: d.registration,
                ),
                step = AddStep.Manual,
                showErrors = false,
                lookup = LookupUi.Idle,
            )
        }
    }

    private fun LookupLeg.toSuggestion(code: FlightCode) = RouteSuggestion(
        code = code,
        from = Airports[from]!!,
        to = Airports[to]!!,
        departure = departure.toLocalTime(),
        arrival = arrival.toLocalTime(),
        lastFlown = departure.toLocalDate(),
    )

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
        if (step == AddStep.Search || ((_state.value.editing || prefilled) && step == AddStep.Manual)) return false
        goTo(if (step == AddStep.Details) AddStep.Manual else AddStep.Search)
        return true
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        if (commitOnly) {
            if (!current.draft.routeComplete()) {
                _state.update { it.copy(step = AddStep.Manual, showErrors = true) }
                return
            }
            _committedDraft.trySend(current.draft)
            return
        }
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
                AddFlightViewModel(container.flights, container.clock, lookup = container.lookup)
            }
        }

        fun editFactory(id: Long) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                AddFlightViewModel(container.flights, container.clock, editingId = id)
            }
        }

        fun prefillFactory(draft: FlightDraft, commitOnly: Boolean = false) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                AddFlightViewModel(
                    repository = container.flights,
                    clock = container.clock,
                    initialDraft = draft,
                    prefilled = true,
                    commitOnly = commitOnly,
                )
            }
        }
    }
}
