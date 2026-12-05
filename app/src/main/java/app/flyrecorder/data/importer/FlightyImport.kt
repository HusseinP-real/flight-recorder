package app.flyrecorder.data.importer

import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.greatCircleKm
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField

/**
 * Reads Flighty's "Export Your Flights" CSV (Profile → Settings → Account Data).
 *
 * Times in the export are local wall-clock times at the relevant airport with no offset
 * (e.g. `2024-05-03T06:00`), so each is resolved in its airport's zone.
 */
object FlightyImport {
    object Col {
        const val AIRLINE = "Airline"
        const val FLIGHT = "Flight"
        const val FROM = "From"
        const val TO = "To"
        const val DEP_TERMINAL = "Dep Terminal"
        const val DEP_GATE = "Dep Gate"
        const val ARR_TERMINAL = "Arr Terminal"
        const val DIVERTED_TO = "Diverted To"
        const val GATE_DEP_SCHEDULED = "Gate Departure (Scheduled)"
        const val GATE_DEP_ACTUAL = "Gate Departure (Actual)"
        const val GATE_ARR_SCHEDULED = "Gate Arrival (Scheduled)"
        const val GATE_ARR_ACTUAL = "Gate Arrival (Actual)"
        const val TAKEOFF_SCHEDULED = "Take off (Scheduled)"
        const val TAKEOFF_ACTUAL = "Take off (Actual)"
        const val LANDING_SCHEDULED = "Landing (Scheduled)"
        const val LANDING_ACTUAL = "Landing (Actual)"
        const val AIRCRAFT = "Aircraft Type Name"
        const val TAIL = "Tail Number"
        const val PNR = "PNR"
        const val SEAT = "Seat"
        const val CABIN = "Cabin Class"
        const val REASON = "Flight Reason"
        const val NOTES = "Notes"
    }

    /** Without these a file can't be a Flighty export. */
    val requiredColumns = listOf(Col.AIRLINE, Col.FLIGHT, Col.FROM, Col.TO, Col.TAKEOFF_SCHEDULED)

    enum class SkipReason { UnknownAirport, UnknownAirline, MissingTime, Incomplete }

    data class Skipped(val line: Int, val reason: SkipReason, val detail: String)

    data class Result(
        val flights: List<FlightEntity>,
        val skipped: List<Skipped>,
        /** Non-empty when the file isn't a Flighty export at all. */
        val missingColumns: List<String> = emptyList(),
    )

    private val timeFormat: DateTimeFormatter = DateTimeFormatterBuilder()
        .appendPattern("yyyy-MM-dd")
        .optionalStart().appendLiteral('T').optionalEnd()
        .optionalStart().appendLiteral(' ').optionalEnd()
        .appendPattern("HH:mm")
        .optionalStart().appendPattern(":ss").optionalEnd()
        .parseDefaulting(ChronoField.SECOND_OF_MINUTE, 0)
        .toFormatter()

    fun parse(text: String, now: Instant, airports: (String) -> Airport?): Result {
        val rows = parseCsv(text)
        if (rows.isEmpty()) return Result(emptyList(), emptyList(), requiredColumns)
        val header = rows.first().map { it.trim() }
        val index = header.withIndex().associate { (i, name) -> name to i }
        val missing = requiredColumns.filter { it !in index }
        if (missing.isNotEmpty()) return Result(emptyList(), emptyList(), missing)
        val cancelCol = header.indexOfFirst { it.contains("cancel", ignoreCase = true) }.takeIf { it >= 0 }

        val flights = mutableListOf<FlightEntity>()
        val skipped = mutableListOf<Skipped>()
        rows.drop(1).forEachIndexed { i, row ->
            val line = i + 2
            fun col(name: String): String? = index[name]?.let { row.getOrNull(it) }?.trim()?.takeIf { it.isNotEmpty() }

            val fromCode = col(Col.FROM)?.uppercase()
            val toCode = col(Col.TO)?.uppercase()
            if (fromCode == null || toCode == null) {
                skipped += Skipped(line, SkipReason.Incomplete, row.take(6).joinToString(" "))
                return@forEachIndexed
            }
            val from = airports(fromCode)
            val to = airports(toCode)
            if (from == null || to == null) {
                skipped += Skipped(line, SkipReason.UnknownAirport, if (from == null) fromCode else toCode)
                return@forEachIndexed
            }

            val rawAirline = col(Col.AIRLINE).orEmpty()
            val rawFlight = col(Col.FLIGHT).orEmpty()
            val (airline, number) = airlineAndNumber(rawAirline, rawFlight) ?: run {
                skipped += Skipped(line, SkipReason.UnknownAirline, "$rawAirline $rawFlight".trim())
                return@forEachIndexed
            }

            // Airline schedules are gate times, and Flighty often leaves the runway columns empty,
            // so prefer gate times and fall back to take-off / landing.
            fun time(zone: ZoneId, vararg names: String): Instant? =
                names.firstNotNullOfOrNull { n -> col(n)?.let { localTime(it, zone) } }
            val depSched = time(from.zone, Col.GATE_DEP_SCHEDULED, Col.TAKEOFF_SCHEDULED)
            val depActual = time(from.zone, Col.GATE_DEP_ACTUAL, Col.TAKEOFF_ACTUAL)
            val arrSched = time(to.zone, Col.GATE_ARR_SCHEDULED, Col.LANDING_SCHEDULED)
            val arrActual = time(to.zone, Col.GATE_ARR_ACTUAL, Col.LANDING_ACTUAL)
            val departure = depSched ?: depActual
            val arrival = arrSched ?: arrActual
            if (departure == null || arrival == null) {
                skipped += Skipped(line, SkipReason.MissingTime, "$airline$number $fromCode-$toCode")
                return@forEachIndexed
            }

            val cancelled = cancelCol?.let { row.getOrNull(it)?.trim()?.lowercase() } in setOf("true", "yes", "1")
            val landedAt = arrActual ?: arrival
            val status = when {
                cancelled -> FlightStatus.Cancelled
                !landedAt.isAfter(now) -> FlightStatus.Landed
                else -> FlightStatus.Scheduled
            }
            val notes = listOfNotNull(
                col(Col.NOTES),
                col(Col.DIVERTED_TO)?.let { "Diverted to ${it.uppercase()}" },
            ).joinToString("\n").ifEmpty { null }

            flights += FlightEntity(
                airlineIata = airline,
                flightNumber = number,
                fromIata = from.iata,
                toIata = to.iata,
                departureScheduled = departure,
                arrivalScheduled = arrival,
                departureActual = depActual,
                arrivalActual = arrActual,
                departureTerminal = col(Col.DEP_TERMINAL),
                arrivalTerminal = col(Col.ARR_TERMINAL),
                gate = col(Col.DEP_GATE),
                seat = col(Col.SEAT)?.uppercase(),
                aircraft = col(Col.AIRCRAFT),
                registration = col(Col.TAIL)?.uppercase(),
                bookingRef = col(Col.PNR)?.filterNot { it.isWhitespace() }?.uppercase(),
                distanceKm = greatCircleKm(from, to),
                status = status,
                notes = notes,
                cabin = col(Col.CABIN)?.let(::cabin),
                purpose = col(Col.REASON)?.let(::purpose),
                createdAt = now,
            )
        }
        return Result(flights, skipped)
    }

    /** Drops flights already in the logbook (and repeats within the file): same flight, route and departure day. */
    fun withoutDuplicates(imported: List<FlightEntity>, existing: List<FlightEntity>): Pair<List<FlightEntity>, Int> {
        fun key(f: FlightEntity) = listOf(f.airlineIata, f.flightNumber.trimStart('0'), f.fromIata, f.toIata,
            f.departureScheduled.atZone(ZoneId.of("UTC")).toLocalDate())
        val seen = existing.mapTo(HashSet()) { key(it) }
        val fresh = imported.filter { seen.add(key(it)) }
        return fresh to (imported.size - fresh.size)
    }

    internal fun localTime(value: String, zone: ZoneId): Instant? =
        runCatching { LocalDateTime.parse(value.trim(), timeFormat).atZone(zone).toInstant() }.getOrNull()

    /** Airline column may hold IATA, ICAO or a name; the flight column may or may not repeat the prefix. */
    internal fun airlineAndNumber(airline: String, flight: String): Pair<String, String>? {
        val f = flight.uppercase().replace(" ", "")
        val prefixed = Regex("^([A-Z0-9]{2}[A-Z]?)(\\d{1,4}[A-Z]?)$").find(f)
            ?.takeIf { m -> m.groupValues[1].any { it.isLetter() } }
        val code = Airlines.resolveIata(airline)
            ?: prefixed?.groupValues?.get(1)?.let(Airlines::resolveIata)
            ?: return null
        val number = when {
            f.all { it.isDigit() } && f.isNotEmpty() -> f
            prefixed != null -> prefixed.groupValues[2]
            else -> Regex("\\d+[A-Z]?$").find(f)?.value ?: return null
        }
        return code to number.trimStart('0').ifEmpty { "0" }
    }

    internal fun cabin(value: String): Cabin? = when (value.lowercase().filter { it.isLetter() }) {
        "economy", "coach", "basiceconomy" -> Cabin.Economy
        "premiumeconomy", "premium" -> Cabin.PremiumEconomy
        "business" -> Cabin.Business
        "first" -> Cabin.First
        else -> null
    }

    internal fun purpose(value: String): TripPurpose? = when (value.lowercase().filter { it.isLetter() }) {
        "leisure", "personal", "vacation", "holiday" -> TripPurpose.Leisure
        "business", "work" -> TripPurpose.Business
        "" -> null
        else -> TripPurpose.Other
    }
}
