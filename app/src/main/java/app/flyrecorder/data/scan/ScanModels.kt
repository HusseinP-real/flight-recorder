package app.flyrecorder.data.scan

import app.flyrecorder.data.Airport
import app.flyrecorder.ui.add.FlightDraft
import java.time.LocalDate
import java.time.LocalTime

/** Axis-aligned pixel bounding box from ML Kit OCR. */
data class OcrBox(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** One recognized line of text with an optional bounding box. */
data class OcrLine(val text: String, val box: OcrBox? = null)

/** Normalized entities produced by ML Kit Entity Extraction (or tests). */
sealed interface ExtractedEntity {
    data class Flight(val airline: String, val number: String, val rawText: String) : ExtractedEntity
    data class Date(val date: LocalDate, val rawText: String) : ExtractedEntity
}

enum class UncertainField { DepartureTime, ArrivalTime, Date, Route }

enum class UncertaintyKind {
    ArrivalCutOffUsual,
    ArrivalMissingUsual,
    DepartureCutOffUsual,
    DepartureMissingUsual,
    TimeCutOffCheck,
    TimeMissingCheck,
    RouteMissingCheck,
    /** Filled in by the on-device model (Gemini Nano); worth a look. */
    ReadByModelCheck,
    /** Filled in by the online model (the user's own key); worth a look. */
    ReadOnlineCheck,
}

data class ImportCandidate(
    val id: String,
    val draft: FlightDraft,
    val uncertain: Set<UncertainField> = emptySet(),
    val uncertaintyKind: UncertaintyKind? = null,
    val alreadyLogged: Boolean = false,
    val highlightBox: OcrBox? = null,
)

/** Partial bits surfaced on the "No flight in this picture" screen and carried into manual entry. */
sealed interface FoundBit {
    data class DateBit(val date: LocalDate) : FoundBit
    data class AirportBit(val airport: Airport) : FoundBit
    data class TimeBit(val time: LocalTime) : FoundBit
    data class SeatBit(val seat: String) : FoundBit
    data class BookingRefBit(val ref: String) : FoundBit
}

data class ScanParseResult(
    val candidates: List<ImportCandidate>,
    val foundBits: List<FoundBit>,
    val fallbackDraft: FlightDraft,
    val readUnitCount: Int,
    val hasCjk: Boolean,
    val flightNumberCount: Int,
)
