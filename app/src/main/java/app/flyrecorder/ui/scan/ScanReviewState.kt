package app.flyrecorder.ui.scan

import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.scan.ImportCandidate
import app.flyrecorder.data.scan.OcrBox
import app.flyrecorder.data.scan.ScreenshotParser
import app.flyrecorder.data.scan.UncertainField
import app.flyrecorder.ui.add.FlightDraft
import app.flyrecorder.ui.add.routeComplete
import app.flyrecorder.ui.add.toEntity
import java.time.Instant

enum class ImportSourceKind { Screenshot, BoardingPass, SelectedText }

enum class ReadingStepStatus { Pending, Active, Done }

data class ReadingUiState(
    val source: ImportSourceKind = ImportSourceKind.Screenshot,
    val progress: Float = 0.15f,
    val step1: ReadingStepStatus = ReadingStepStatus.Active,
    val step2: ReadingStepStatus = ReadingStepStatus.Pending,
    val step3: ReadingStepStatus = ReadingStepStatus.Pending,
    val readUnitCount: Int = 0,
    val hasCjk: Boolean = false,
    val flightCount: Int = 0,
    val boxes: List<OcrBox> = emptyList(),
    /** Gemini Nano is reading too: the chip under the steps names it. */
    val usesModel: Boolean = false,
    /** Set while the online model is being asked: "Claude", or the custom server's host. */
    val onlineProvider: String? = null,
    /** The phone found flights before asking online. */
    val localFound: Boolean = false,
)

sealed interface SubmitAction {
    data class SaveEntities(val entities: List<FlightEntity>) : SubmitAction
    data class NeedsCompletion(val candidateId: String, val draft: FlightDraft) : SubmitAction
}

data class ReviewUiState(
    val source: ImportSourceKind,
    val sourceTimeLabel: String,
    val rawText: String,
    val candidates: List<ImportCandidate>,
    val selectedIds: Set<String>,
    val saving: Boolean = false,
) {
    val selectedCount: Int get() = candidates.count { it.id in selectedIds }

    fun toggle(id: String): ReviewUiState {
        if (candidates.none { it.id == id }) return this
        val next = if (id in selectedIds) selectedIds - id else selectedIds + id
        return copy(selectedIds = next)
    }

    fun updateCandidate(id: String, draft: FlightDraft, existingFlights: List<FlightEntity>): ReviewUiState {
        val updatedList = candidates.map { c ->
            if (c.id != id) c
            else {
                val remainingUncertain = buildSet {
                    if (draft.date == null && UncertainField.Date in c.uncertain) add(UncertainField.Date)
                    if ((draft.from == null || draft.to == null) && UncertainField.Route in c.uncertain) add(UncertainField.Route)
                    if (draft.departure == null) add(UncertainField.DepartureTime)
                    if (draft.arrival == null) add(UncertainField.ArrivalTime)
                }
                c.copy(
                    draft = draft,
                    uncertain = remainingUncertain,
                    uncertaintyKind = if (remainingUncertain.isEmpty()) null else c.uncertaintyKind,
                    alreadyLogged = ScreenshotParser.isAlreadyLogged(draft, existingFlights),
                )
            }
        }
        return copy(candidates = updatedList, selectedIds = selectedIds + id)
    }

    fun resolveSubmit(now: Instant): SubmitAction? {
        val chosen = candidates.filter { it.id in selectedIds }
        if (chosen.isEmpty()) return null
        val incomplete = chosen.firstOrNull { !it.draft.routeComplete() }
        if (incomplete != null) {
            return SubmitAction.NeedsCompletion(incomplete.id, incomplete.draft)
        }
        val entities = chosen.mapNotNull { it.draft.toEntity(now) }
        return if (entities.size == chosen.size) SubmitAction.SaveEntities(entities) else null
    }
}

fun initialReviewState(
    source: ImportSourceKind,
    sourceTimeLabel: String,
    rawText: String,
    candidates: List<ImportCandidate>,
): ReviewUiState = ReviewUiState(
    source = source,
    sourceTimeLabel = sourceTimeLabel,
    rawText = rawText,
    candidates = candidates,
    selectedIds = candidates.filterNot { it.alreadyLogged }.mapTo(LinkedHashSet()) { it.id },
)
