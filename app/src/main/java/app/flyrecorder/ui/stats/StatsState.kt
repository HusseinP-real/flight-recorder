package app.flyrecorder.ui.stats

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.model.FlightStatus
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** Year chip on the Stats page; null year = all time. */
data class StatsYear(val year: Int?)

data class Ranked(val label: String, val count: Int)

/** One end of the longest / shortest record. */
data class RecordFlight(val id: Long, val km: Int, val fromIata: String, val toIata: String)

data class StatsUiState(
    val loading: Boolean = true,
    val years: List<StatsYear> = emptyList(),
    val selected: StatsYear = StatsYear(null),
    val flights: Int = 0,
    val km: Long = 0,
    /** Distance as laps of the equator. */
    val aroundEarth: Double = 0.0,
    val inAir: Duration = Duration.ZERO,
    val airports: Int = 0,
    val airlines: Int = 0,
    val countries: Int = 0,
    val aircraftTypes: Int = 0,
    val topRoutes: List<Ranked> = emptyList(),
    val topAirports: List<Ranked> = emptyList(),
    val topAirlines: List<Ranked> = emptyList(),
    val topAircraft: List<Ranked> = emptyList(),
    val longest: RecordFlight? = null,
    val shortest: RecordFlight? = null,
)

const val EARTH_CIRCUMFERENCE_KM = 40_075.0

/** A flight counts once it has landed (actual arrival if known) and wasn't cancelled. */
fun FlightEntity.isFlown(now: Instant): Boolean =
    status != FlightStatus.Cancelled && (arrivalActual ?: arrivalScheduled) <= now

fun FlightEntity.airTime(): Duration {
    val d = Duration.between(departureActual ?: departureScheduled, arrivalActual ?: arrivalScheduled)
    return if (d.isNegative) Duration.ZERO else d
}

/** Route key with the two airports in alphabetical order, so SYD→MEL and MEL→SYD are one route. */
fun routeLabel(a: String, b: String): String = if (a <= b) "$a ⇄ $b" else "$b ⇄ $a"

private fun <T> List<T>.rank(limit: Int, key: (T) -> String?): List<Ranked> =
    mapNotNull(key)
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(limit)
        .map { Ranked(it.key, it.value) }

data class YearSelection(val years: List<StatsYear>, val active: StatsYear, val flights: List<FlightEntity>)

/**
 * Flown flights for the chosen year chip (local departure year at the origin airport). Chips list
 * years newest first, then All time; no choice yet, or a year with nothing flown, means the newest year.
 * Shared by Stats and Map.
 */
fun selectFlown(all: List<FlightEntity>, selected: StatsYear?, now: Instant, airports: (String) -> Airport?): YearSelection {
    val flown = all.filter { it.isFlown(now) }
    fun FlightEntity.year() = departureScheduled.atZone(airports(fromIata)?.zone ?: ZoneOffset.UTC).year
    val years = flown.map { it.year() }.distinct().sortedDescending().map { StatsYear(it) } + StatsYear(null)
    val active = if (selected != null && selected in years) selected else years.first()
    return YearSelection(years, active, if (active.year == null) flown else flown.filter { it.year() == active.year })
}

/** Stats over flown flights for the chosen year (see [selectFlown]). */
fun buildStatsState(
    all: List<FlightEntity>,
    selected: StatsYear?,
    now: Instant,
    airports: (String) -> Airport?,
    limit: Int = 4,
): StatsUiState {
    val (years, active, flights) = selectFlown(all, selected, now, airports)

    val km = flights.sumOf { it.distanceKm.toLong() }
    val airportCodes = flights.flatMap { listOf(it.fromIata, it.toIata) }
    val byDistance = flights.sortedWith(compareBy<FlightEntity> { it.distanceKm }.thenBy { it.departureScheduled })
    fun FlightEntity.record() = RecordFlight(id, distanceKm, fromIata, toIata)

    return StatsUiState(
        loading = false,
        years = years,
        selected = active,
        flights = flights.size,
        km = km,
        aroundEarth = km / EARTH_CIRCUMFERENCE_KM,
        inAir = flights.fold(Duration.ZERO) { acc, f -> acc + f.airTime() },
        airports = airportCodes.distinct().size,
        airlines = flights.map { it.airlineIata }.distinct().size,
        countries = airportCodes.distinct().mapNotNull { airports(it)?.countryCode }.distinct().size,
        aircraftTypes = flights.mapNotNull { it.aircraft?.trim()?.uppercase()?.ifEmpty { null } }.distinct().size,
        topRoutes = flights.rank(limit) { routeLabel(it.fromIata, it.toIata) },
        topAirports = airportCodes.rank(limit) { it },
        topAirlines = flights.rank(limit) { it.airlineIata },
        topAircraft = flights.mapNotNull { it.aircraft?.trim()?.ifEmpty { null } }.let { names ->
            // Count "Boeing 737-800" and "boeing 737-800" together; show the first spelling seen.
            val spelling = names.reversed().associateBy { it.uppercase() }
            names.rank(limit) { it.uppercase() }.map { it.copy(label = spelling.getValue(it.label)) }
        },
        longest = byDistance.lastOrNull()?.record(),
        shortest = byDistance.firstOrNull()?.takeIf { flights.size > 1 }?.record(),
    )
}
