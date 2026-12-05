package app.flyrecorder.ui.importer

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.importer.FlightyImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Reading : ImportUiState
    data class Preview(
        val fileName: String?,
        val fresh: List<FlightEntity>,
        val duplicates: Int,
        val skipped: List<FlightyImport.Skipped>,
        val importing: Boolean = false,
    ) : ImportUiState
    data class NotFlighty(val missingColumns: List<String>) : ImportUiState
    data object Unreadable : ImportUiState
    data class Done(val count: Int) : ImportUiState
}

class ImportViewModel(
    private val repository: FlightRepository,
    private val resolver: ContentResolver,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    fun read(uri: Uri) {
        _state.value = ImportUiState.Reading
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                val text = runCatching {
                    resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull() ?: return@withContext ImportUiState.Unreadable
                val result = FlightyImport.parse(text, clock.instant()) { Airports[it] }
                if (result.missingColumns.isNotEmpty()) return@withContext ImportUiState.NotFlighty(result.missingColumns)
                val (fresh, dupes) = FlightyImport.withoutDuplicates(result.flights, repository.flights.first())
                ImportUiState.Preview(displayName(uri), fresh.sortedByDescending { it.departureScheduled }, dupes, result.skipped)
            }
        }
    }

    fun import() {
        val preview = _state.value as? ImportUiState.Preview ?: return
        if (preview.importing || preview.fresh.isEmpty()) return
        _state.value = preview.copy(importing = true)
        viewModelScope.launch {
            repository.addAll(preview.fresh)
            _state.value = ImportUiState.Done(preview.fresh.size)
        }
    }

    fun reset() {
        _state.value = ImportUiState.Idle
    }

    private fun displayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FlyApplication
                ImportViewModel(app.container.flights, app.contentResolver, app.container.clock)
            }
        }
    }
}
