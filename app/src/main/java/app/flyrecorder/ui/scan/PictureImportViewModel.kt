package app.flyrecorder.ui.scan

import android.app.Application
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateFormat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.R
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.data.scan.FlightScanner
import app.flyrecorder.data.scan.FoundBit
import app.flyrecorder.data.scan.ScanProgress
import app.flyrecorder.data.online.OnlineError
import app.flyrecorder.ui.add.FlightDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface PictureImportUiState {
    data class Reading(
        val reading: ReadingUiState,
        val preview: Bitmap? = null,
        val imageWidth: Int = 0,
        val imageHeight: Int = 0,
        val rawTextPreview: String? = null,
    ) : PictureImportUiState

    data class Review(
        val review: ReviewUiState,
        val preview: Bitmap? = null,
        val editingCandidateId: String? = null,
    ) : PictureImportUiState

    data class NoFlight(
        val source: ImportSourceKind,
        val bits: List<FoundBit>,
        val fallbackDraft: FlightDraft,
        val rawText: String,
    ) : PictureImportUiState

    data object Unreadable : PictureImportUiState
}

sealed interface ImportNavEvent {
    data class OpenFlight(val id: Long) : ImportNavEvent
    data object DoneMultiple : ImportNavEvent
    data class FillInManual(val draft: FlightDraft, val candidateId: String? = null) : ImportNavEvent
}

class PictureImportViewModel(
    private val app: Application,
    private val repository: FlightRepository,
    private val scanner: FlightScanner,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow<PictureImportUiState>(
        PictureImportUiState.Reading(ReadingUiState()),
    )
    val state: StateFlow<PictureImportUiState> = _state.asStateFlow()

    /** The online model was asked and failed (provider name, reason); shown once by the screen. */
    private val _onlineFailure = MutableStateFlow<Pair<String, OnlineError>?>(null)
    val onlineFailure: StateFlow<Pair<String, OnlineError>?> = _onlineFailure.asStateFlow()
    fun onlineFailureShown() { _onlineFailure.value = null }

    private val _events = Channel<ImportNavEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var scanJob: Job? = null

    init {
        scanner.prepareModel()
    }
    private var cachedExisting: List<FlightEntity> = emptyList()
    private var previewBitmap: Bitmap? = null
    private var previewWidth: Int = 0
    private var previewHeight: Int = 0
    private var sourceTime: Pair<String, String?> = formatNowParts()

    fun startFromImage(uri: Uri) {
        scanJob?.cancel()
        _state.value = PictureImportUiState.Reading(ReadingUiState(source = ImportSourceKind.Screenshot))
        scanJob = viewModelScope.launch {
            val existing = repository.flights.first()
            cachedExisting = existing
            val (bmp, dims) = loadPreview(uri)
            previewBitmap = bmp
            previewWidth = dims.first
            previewHeight = dims.second
            sourceTime = loadSourceTimeParts(uri)
            updateReadingPreview(bmp, dims.first, dims.second)

            scanner.scanImage(uri, existing).collect { progress ->
                when (progress) {
                    ScanProgress.ReadingText -> {
                        _state.value = PictureImportUiState.Reading(
                            reading = ReadingUiState(
                                source = ImportSourceKind.Screenshot,
                                progress = 0.25f,
                                step1 = ReadingStepStatus.Active,
                                step2 = ReadingStepStatus.Pending,
                                step3 = ReadingStepStatus.Pending,
                            ),
                            preview = previewBitmap,
                            imageWidth = previewWidth,
                            imageHeight = previewHeight,
                        )
                    }
                    is ScanProgress.FindingFlights -> {
                        _state.value = PictureImportUiState.Reading(
                            reading = ReadingUiState(
                                source = ImportSourceKind.Screenshot,
                                progress = 0.6f,
                                step1 = ReadingStepStatus.Done,
                                step2 = ReadingStepStatus.Active,
                                step3 = ReadingStepStatus.Pending,
                                readUnitCount = progress.readUnitCount,
                                hasCjk = progress.hasCjk,
                                boxes = progress.boxes,
                                usesModel = progress.usesModel,
                            ),
                            preview = previewBitmap,
                            imageWidth = previewWidth,
                            imageHeight = previewHeight,
                        )
                    }
                    is ScanProgress.MatchingAirports -> {
                        _state.value = PictureImportUiState.Reading(
                            reading = ReadingUiState(
                                source = ImportSourceKind.Screenshot,
                                progress = 0.88f,
                                step1 = ReadingStepStatus.Done,
                                step2 = ReadingStepStatus.Done,
                                step3 = ReadingStepStatus.Active,
                                readUnitCount = progress.readUnitCount,
                                hasCjk = progress.hasCjk,
                                flightCount = progress.flightCount,
                                boxes = progress.boxes,
                                usesModel = progress.usesModel,
                            ),
                            preview = previewBitmap,
                            imageWidth = previewWidth,
                            imageHeight = previewHeight,
                        )
                    }
                    is ScanProgress.AskingOnline -> {
                        _state.value = PictureImportUiState.Reading(
                            reading = ReadingUiState(
                                source = ImportSourceKind.Screenshot,
                                progress = 0.7f,
                                step1 = ReadingStepStatus.Done,
                                step2 = ReadingStepStatus.Active,
                                step3 = ReadingStepStatus.Pending,
                                readUnitCount = progress.readUnitCount,
                                boxes = progress.boxes,
                                onlineProvider = progress.provider,
                                localFound = progress.localFound,
                            ),
                            preview = previewBitmap,
                            imageWidth = previewWidth,
                            imageHeight = previewHeight,
                        )
                    }
                    is ScanProgress.Finished -> finishScan(progress)
                    ScanProgress.Unreadable -> _state.value = PictureImportUiState.Unreadable
                }
            }
        }
    }

    fun startFromBcbp(raw: String) {
        scanJob?.cancel()
        previewBitmap = null
        sourceTime = formatNowParts()
        _state.value = PictureImportUiState.Reading(
            ReadingUiState(source = ImportSourceKind.BoardingPass, progress = 0.7f, step1 = ReadingStepStatus.Done, step2 = ReadingStepStatus.Done, step3 = ReadingStepStatus.Active),
            rawTextPreview = raw,
        )
        scanJob = viewModelScope.launch {
            val existing = repository.flights.first()
            cachedExisting = existing
            val result = scanner.scanBcbp(raw, existing)
            if (result != null && result.candidates.isNotEmpty()) {
                _state.value = PictureImportUiState.Review(
                    review = initialReviewState(ImportSourceKind.BoardingPass, formatSourceTimeLabel(), raw, result.candidates),
                    preview = null,
                )
            } else {
                _state.value = PictureImportUiState.NoFlight(
                    source = ImportSourceKind.BoardingPass,
                    bits = emptyList(),
                    fallbackDraft = FlightDraft(),
                    rawText = raw,
                )
            }
        }
    }

    fun startFromText(text: String) {
        scanJob?.cancel()
        previewBitmap = null
        sourceTime = formatNowParts()
        _state.value = PictureImportUiState.Reading(
            ReadingUiState(source = ImportSourceKind.SelectedText, progress = 0.45f, step1 = ReadingStepStatus.Done, step2 = ReadingStepStatus.Active),
            rawTextPreview = text,
        )
        scanJob = viewModelScope.launch {
            if (scanner.modelReady()) {
                (_state.value as? PictureImportUiState.Reading)?.let { r ->
                    _state.value = r.copy(reading = r.reading.copy(usesModel = true))
                }
            }
            val existing = repository.flights.first()
            cachedExisting = existing
            val finished = scanner.scanText(text, existing) { provider ->
                (_state.value as? PictureImportUiState.Reading)?.let { r ->
                    _state.value = r.copy(reading = r.reading.copy(onlineProvider = provider, progress = 0.7f))
                }
            }
            finishScan(finished)
        }
    }

    private fun finishScan(progress: ScanProgress.Finished) {
        progress.onlineError?.let { e -> _onlineFailure.value = progress.online.orEmpty() to e }
        val r = progress.result
        if (r.candidates.isEmpty()) {
            _state.value = PictureImportUiState.NoFlight(
                source = progress.source,
                bits = r.foundBits,
                fallbackDraft = r.fallbackDraft,
                rawText = progress.rawText,
            )
        } else {
            _state.value = PictureImportUiState.Review(
                review = initialReviewState(progress.source, formatSourceTimeLabel(), progress.rawText, r.candidates),
                preview = previewBitmap,
            )
        }
    }

    fun toggleCandidate(id: String) {
        val current = _state.value as? PictureImportUiState.Review ?: return
        _state.value = current.copy(review = current.review.toggle(id))
    }

    fun openEditCandidate(id: String) {
        val current = _state.value as? PictureImportUiState.Review ?: return
        _state.value = current.copy(editingCandidateId = id)
    }

    fun dismissEditCandidate() {
        val current = _state.value as? PictureImportUiState.Review ?: return
        _state.value = current.copy(editingCandidateId = null)
    }

    fun applyEditedCandidate(draft: FlightDraft) {
        val current = _state.value as? PictureImportUiState.Review ?: return
        val id = current.editingCandidateId ?: return
        _state.value = current.copy(
            review = current.review.updateCandidate(id, draft, cachedExisting),
            editingCandidateId = null,
        )
    }

    fun submitSelected() {
        val current = _state.value as? PictureImportUiState.Review ?: return
        if (current.review.saving) return
        val action = current.review.resolveSubmit(clock.instant()) ?: return
        when (action) {
            is SubmitAction.NeedsCompletion -> {
                if (current.review.selectedCount == 1) {
                    _events.trySend(ImportNavEvent.FillInManual(action.draft, action.candidateId))
                } else {
                    _state.value = current.copy(editingCandidateId = action.candidateId)
                }
            }
            is SubmitAction.SaveEntities -> {
                _state.value = current.copy(review = current.review.copy(saving = true))
                viewModelScope.launch {
                    if (action.entities.size == 1) {
                        val id = repository.add(action.entities.single())
                        _events.send(ImportNavEvent.OpenFlight(id))
                    } else {
                        repository.addAll(action.entities)
                        _events.send(ImportNavEvent.DoneMultiple)
                    }
                }
            }
        }
    }

    fun fillInManualFromEmpty() {
        val current = _state.value as? PictureImportUiState.NoFlight ?: return
        _events.trySend(ImportNavEvent.FillInManual(current.fallbackDraft))
    }

    private fun updateReadingPreview(bmp: Bitmap?, width: Int, height: Int) {
        val current = _state.value as? PictureImportUiState.Reading ?: return
        _state.value = current.copy(preview = bmp, imageWidth = width, imageHeight = height)
    }

    private suspend fun loadPreview(uri: Uri): Pair<Bitmap?, Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val resolver: ContentResolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (_: Exception) {
        }
        val origW = bounds.outWidth.coerceAtLeast(1)
        val origH = bounds.outHeight.coerceAtLeast(1)
        var sample = 1
        while (maxOf(origW, origH) / sample > 1080) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
        bmp to (origW to origH)
    }

    private suspend fun loadSourceTimeParts(uri: Uri): Pair<String, String?> = withContext(Dispatchers.IO) {
        val modifiedMs = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, "last_modified"), null, null, null)?.use { c ->
                val idx = c.getColumnIndex("last_modified")
                if (c.moveToFirst() && idx >= 0) c.getLong(idx) else null
            }
        }.getOrNull()?.takeIf { it > 0L }

        if (modifiedMs != null) {
            val zdt = Instant.ofEpochMilli(modifiedMs).atZone(clock.zone)
            val timeStr = formatTime(zdt.hour, zdt.minute)
            val today = LocalDate.now(clock)
            if (zdt.toLocalDate() == today) {
                timeStr to null
            } else {
                val dateFmt = DateTimeFormatter.ofPattern(
                    DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMM"),
                )
                timeStr to dateFmt.format(zdt)
            }
        } else {
            formatNowParts()
        }
    }

    private fun formatNowParts(): Pair<String, String?> {
        val now = clock.instant().atZone(clock.zone)
        return formatTime(now.hour, now.minute) to null
    }

    /** Encodes `time|date?` for localized formatting in Compose (where Activity locale is applied). */
    private fun formatSourceTimeLabel(): String {
        val (time, date) = sourceTime
        return if (date == null) "today|$time" else "$date $time"
    }

    private fun formatTime(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FlyApplication
                val c = app.container
                PictureImportViewModel(app, c.flights, c.scanner, c.clock)
            }
        }
    }
}
