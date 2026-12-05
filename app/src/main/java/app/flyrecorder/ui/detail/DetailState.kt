package app.flyrecorder.ui.detail

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class SeatPosition { Window, Middle, Aisle }

sealed interface Timing {
    /** Departure is [days] calendar days away in the user's zone (0 = today). */
    data class Departs(val days: Long) : Timing
    data object InAir : Timing
    data class Flown(val date: String) : Timing
    /** Cancelled flights never "fly": show the date they were scheduled for instead. */
    data class Cancelled(val date: String) : Timing
}

data class FlownBefore(val times: Int, val lastDate: String, val lastFrom: String, val lastTo: String)

data class FlightDetail(
    val id: Long,
    val flightCode: String,
    val airlineIata: String,
    val dateLabel: String,
    val fromIata: String,
    val toIata: String,
    val fromCity: String,
    val toCity: String,
    val fromAirport: String,
    val toAirport: String,
    val distanceKm: Int,
    val duration: Duration,
    val status: FlightStatus,
    val timing: Timing,
    val departureTime: String,
    val departureZone: String,
    val arrivalTime: String,
    val arrivalZone: String,
    val departureTerminal: String?,
    val gate: String?,
    val arrivalTerminal: String?,
    val baggageBelt: String?,
    val aircraft: String?,
    val registration: String?,
    val seat: String?,
    val seatPosition: SeatPosition?,
    val cabin: Cabin?,
    val purpose: TripPurpose?,
    val bookingRef: String?,
    val flownBefore: FlownBefore?,
)

data class DetailUiState(val loading: Boolean = true, val flight: FlightDetail? = null)

data class DetailFormats(
    val date: DateTimeFormatter,
    val fullDate: DateTimeFormatter,
    val time: DateTimeFormatter,
)

private val zoneAbbrev = DateTimeFormatter.ofPattern("zzz", Locale.forLanguageTag("en-AU"))
private val zoneOffset = DateTimeFormatter.ofPattern("O")

/** "AEDT", "AWST", "SGT"…; falls back to a short offset like "GMT+9" when there's no abbreviation. */
fun zoneLabel(t: ZonedDateTime): String =
    zoneAbbrev.format(t).takeUnless { it.startsWith("GMT") || it.startsWith("UTC") } ?: zoneOffset.format(t)

/** Rough seat position from the seat letter and aircraft type. Good enough for common AU fleets. */
fun seatPosition(seat: String?, aircraft: String?): SeatPosition? {
    val letter = seat?.trim()?.lastOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: return null
    // Without the aircraft type only seat A is certain (a window on every layout).
    if (aircraft.isNullOrBlank()) return if (letter == 'A') SeatPosition.Window else null
    val type = aircraft.uppercase()
    val turboprop = "DASH" in type || "ATR" in type || "Q400" in type
    val narrow = listOf("737", "A32", "A31", "A22", "717", "E19", "E17").any { it in type }
    return when {
        turboprop -> if (letter == 'A' || letter == 'D') SeatPosition.Window else SeatPosition.Aisle
        narrow -> when (letter) {
            'A', 'F' -> SeatPosition.Window
            'C', 'D' -> SeatPosition.Aisle
            else -> SeatPosition.Middle
        }
        else -> when (letter) {
            'A', 'K' -> SeatPosition.Window
            'C', 'D', 'G', 'H' -> SeatPosition.Aisle
            else -> SeatPosition.Middle
        }
    }
}

fun buildDetailState(
    flight: FlightEntity?,
    all: List<FlightEntity>,
    now: Instant,
    userZone: ZoneId,
    f: DetailFormats,
): DetailUiState {
    if (flight == null) return DetailUiState(loading = false)
    val from = Airports[flight.fromIata]
    val to = Airports[flight.toIata]
    val utc = ZoneId.of("UTC")
    val dep = flight.departureScheduled.atZone(from?.zone ?: utc)
    val arr = flight.arrivalScheduled.atZone(to?.zone ?: utc)
    val depAt = flight.departureActual ?: flight.departureScheduled
    val arrAt = flight.arrivalActual ?: flight.arrivalScheduled

    val timing = when {
        flight.status == FlightStatus.Cancelled -> Timing.Cancelled(f.date.format(dep))
        now < depAt -> Timing.Departs(
            ChronoUnit.DAYS.between(now.atZone(userZone).toLocalDate(), depAt.atZone(userZone).toLocalDate()),
        )
        now < arrAt -> Timing.InAir
        else -> Timing.Flown(f.date.format(dep))
    }

    val flownBefore = flight.registration?.let { rego ->
        val same = all.filter {
            it.registration.equals(rego, ignoreCase = true) && it.id != flight.id && it.status != FlightStatus.Cancelled
        }
        val last = same.filter { it.departureScheduled < flight.departureScheduled }.maxByOrNull { it.departureScheduled }
            ?: same.maxByOrNull { it.departureScheduled }
        last?.let {
            FlownBefore(
                times = same.size + 1,
                lastDate = f.fullDate.format(it.departureScheduled.atZone(Airports[it.fromIata]?.zone ?: utc)),
                lastFrom = it.fromIata,
                lastTo = it.toIata,
            )
        }
    }

    return DetailUiState(
        loading = false,
        flight = FlightDetail(
            id = flight.id,
            flightCode = flight.flightCode,
            airlineIata = flight.airlineIata,
            dateLabel = f.date.format(dep),
            fromIata = flight.fromIata,
            toIata = flight.toIata,
            fromCity = from?.city ?: flight.fromIata,
            toCity = to?.city ?: flight.toIata,
            fromAirport = from?.name ?: flight.fromIata,
            toAirport = to?.name ?: flight.toIata,
            distanceKm = flight.distanceKm,
            duration = Duration.between(flight.departureScheduled, flight.arrivalScheduled),
            status = flight.status,
            timing = timing,
            departureTime = f.time.format(dep),
            departureZone = zoneLabel(dep),
            arrivalTime = f.time.format(arr),
            arrivalZone = zoneLabel(arr),
            departureTerminal = flight.departureTerminal,
            gate = flight.gate,
            arrivalTerminal = flight.arrivalTerminal,
            baggageBelt = flight.baggageBelt,
            aircraft = flight.aircraft,
            registration = flight.registration,
            seat = flight.seat,
            seatPosition = seatPosition(flight.seat, flight.aircraft),
            cabin = flight.cabin,
            purpose = flight.purpose,
            bookingRef = flight.bookingRef,
            flownBefore = flownBefore,
        ),
    )
}
