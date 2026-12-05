package app.flyrecorder.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.FlightRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
)

class AddFlightViewModel(
    private val repository: FlightRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(AddFlightUiState(draft = FlightDraft(date = today())))
    val state: StateFlow<AddFlightUiState> = _state.asStateFlow()

    private val _saved = Channel<Long>(Channel.BUFFERED)
    /** Emits the new flight's id once it is stored. */
    val saved = _saved.receiveAsFlow()

    fun today(): LocalDate = LocalDate.now(clock)

    fun edit(transform: (FlightDraft) -> FlightDraft) = _state.update { it.copy(draft = transform(it.draft)) }

    fun goTo(step: AddStep) = _state.update { it.copy(step = step, showErrors = false) }

    /** Manual → Details, if the route and times are complete. */
    fun continueFromManual() = _state.update {
        if (it.draft.routeComplete()) it.copy(step = AddStep.Details, showErrors = false) else it.copy(showErrors = true)
    }

    /** Returns false when there is no earlier step (the caller should close the screen). */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == AddStep.Search) return false
        goTo(if (step == AddStep.Details) AddStep.Manual else AddStep.Search)
        return true
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val entity = current.draft.toEntity(clock.instant()) ?: run {
            _state.update { it.copy(step = AddStep.Manual, showErrors = true) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val id = repository.add(entity)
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
    }
}
