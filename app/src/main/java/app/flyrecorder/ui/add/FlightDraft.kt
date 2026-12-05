package app.flyrecorder.ui.add

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.greatCircleKm
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** What the user has typed so far in Add Flight. Everything is optional until save. */
data class FlightDraft(
    val flightNumber: String = "",
    val date: LocalDate? = null,
    val from: Airport? = null,
    val to: Airport? = null,
    val departure: LocalTime? = null,
    val arrival: LocalTime? = null,
    val seat: String = "",
    val cabin: Cabin = Cabin.Economy,
    val purpose: TripPurpose = TripPurpose.Leisure,
    val notes: String = "",
)

enum class DraftError { FlightNumber, From, To, SameAirport, Date, Departure, Arrival }

data class FlightCode(val airline: String, val number: String)

private val codeRegex = Regex("^([A-Z0-9]{2})\\s?(\\d{1,4}[A-Z]?)$")

/** "qf 401" → QF / 401. Airline designators are two characters (letters or a digit + letter). */
fun parseFlightCode(input: String): FlightCode? {
    val m = codeRegex.matchEntire(input.trim().uppercase()) ?: return null
    val (airline, number) = m.destructured
    if (airline.all { it.isDigit() }) return null
    return FlightCode(airline, number.trimStart('0').ifEmpty { "0" })
}

data class Schedule(val departure: Instant, val arrival: Instant) {
    val duration: Duration get() = Duration.between(departure, arrival)
}

/**
 * Departure and arrival instants from local wall-clock times. The arrival date isn't asked for:
 * we take the arrival day (from the day before to two days after departure) that gives the
 * shortest positive flight time, which covers overnight and date-line flights.
 */
fun FlightDraft.schedule(): Schedule? {
    val from = from ?: return null
    val to = to ?: return null
    val date = date ?: return null
    val depTime = departure ?: return null
    val arrTime = arrival ?: return null
    val dep = date.atTime(depTime).atZone(from.zone).toInstant()
    val arr = (-1L..2L)
        .map { date.plusDays(it).atTime(arrTime).atZone(to.zone).toInstant() }
        .filter { it > dep }
        .minOrNull() ?: return null
    return Schedule(dep, arr)
}

fun FlightDraft.distanceKm(): Int? {
    val a = from ?: return null
    val b = to ?: return null
    return greatCircleKm(a, b)
}

fun FlightDraft.errors(): Set<DraftError> = buildSet {
    if (parseFlightCode(flightNumber) == null) add(DraftError.FlightNumber)
    if (from == null) add(DraftError.From)
    if (to == null) add(DraftError.To)
    if (from != null && from == to) add(DraftError.SameAirport)
    if (date == null) add(DraftError.Date)
    if (departure == null) add(DraftError.Departure)
    if (arrival == null) add(DraftError.Arrival)
}

/** The route/time part of the form (everything on the manual step) is complete. */
fun FlightDraft.routeComplete(): Boolean = errors().isEmpty() && schedule() != null

fun FlightDraft.toEntity(now: Instant): FlightEntity? {
    if (!routeComplete()) return null
    val code = parseFlightCode(flightNumber)!!
    val schedule = schedule()!!
    return FlightEntity(
        airlineIata = code.airline,
        flightNumber = code.number,
        fromIata = from!!.iata,
        toIata = to!!.iata,
        departureScheduled = schedule.departure,
        arrivalScheduled = schedule.arrival,
        seat = seat.trim().uppercase().ifEmpty { null },
        aircraft = null,
        distanceKm = distanceKm()!!,
        status = if (schedule.arrival <= now) FlightStatus.Landed else FlightStatus.Scheduled,
        notes = notes.trim().ifEmpty { null },
        cabin = cabin,
        purpose = purpose,
        createdAt = now,
    )
}

/** "1835" or "835" → 18:35 / 08:35; anything else (incomplete, 2460…) → null. */
fun parseTimeDigits(digits: String): LocalTime? {
    if (digits.length !in 3..4 || !digits.all { it.isDigit() }) return null
    val padded = digits.padStart(4, '0')
    val h = padded.take(2).toInt()
    val m = padded.takeLast(2).toInt()
    return if (h in 0..23 && m in 0..59) LocalTime.of(h, m) else null
}

fun LocalTime.toDigits(): String = "%02d%02d".format(hour, minute)

/** A route the user has flown before under a flight code, offered while typing a flight number. */
data class RouteSuggestion(
    val code: FlightCode,
    val from: Airport,
    val to: Airport,
    val departure: LocalTime,
    val arrival: LocalTime,
    val lastFlown: LocalDate,
)

/**
 * Past flights whose code starts with what's typed ("QF" → QF401, QF1…), newest first, one per
 * code + route. Times are the local scheduled times at each airport. Empty input lists recent flights.
 */
fun routeSuggestions(
    input: String,
    history: List<FlightEntity>,
    airports: (String) -> Airport?,
    limit: Int = 5,
): List<RouteSuggestion> {
    val q = input.uppercase().filter { it.isLetterOrDigit() }
    return history
        .sortedByDescending { it.departureScheduled }
        .filter { it.status != FlightStatus.Cancelled && it.flightCode.startsWith(q) }
        .distinctBy { Triple(it.flightCode, it.fromIata, it.toIata) }
        .mapNotNull { f ->
            val from = airports(f.fromIata) ?: return@mapNotNull null
            val to = airports(f.toIata) ?: return@mapNotNull null
            val dep = f.departureScheduled.atZone(from.zone)
            RouteSuggestion(
                code = FlightCode(f.airlineIata, f.flightNumber),
                from = from,
                to = to,
                departure = dep.toLocalTime(),
                arrival = f.arrivalScheduled.atZone(to.zone).toLocalTime(),
                lastFlown = dep.toLocalDate(),
            )
        }
        .take(if (q.isEmpty()) 3 else limit)
}

/** Fills route and times from a suggestion, keeping the chosen date. */
fun FlightDraft.apply(s: RouteSuggestion): FlightDraft = copy(
    flightNumber = s.code.airline + s.code.number,
    from = s.from,
    to = s.to,
    departure = s.departure,
    arrival = s.arrival,
)
