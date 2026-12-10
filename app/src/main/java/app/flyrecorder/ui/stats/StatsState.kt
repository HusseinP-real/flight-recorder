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

/** A record flight; [duration] is its time in the air. */
data class RecordFlight(val id: Long, val km: Int, val fromIata: String, val toIata: String, val duration: Duration = Duration.ZERO)

/** A route flown in either direction, airports in alphabetical order. */
data class RouteRank(val a: String, val b: String, val km: Int, val flights: Int) {
    val key: String get() = "$a-$b"
}

/** One bar of the overview chart: flights in a month (1–12) for a year chip, or in a year for All time. */
data class ChartBar(val label: Int, val flights: Int)

/** The busiest month of the chosen year ([month] 1–12), or the busiest year for All time ([month] null). */
data class Busiest(val year: Int, val month: Int?, val flights: Int, val km: Long)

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
    val chart: List<ChartBar> = emptyList(),
    val topRoutes: List<RouteRank> = emptyList(),
    val topAirports: List<Ranked> = emptyList(),
    val topAirlines: List<Ranked> = emptyList(),
    val topCountries: List<Ranked> = emptyList(),
    val topAircraft: List<Ranked> = emptyList(),
    val longest: RecordFlight? = null,
    val shortest: RecordFlight? = null,
    val longestTime: RecordFlight? = null,
    val busiest: Busiest? = null,
    val averageTime: Duration = Duration.ZERO,
    val averageKm: Int = 0,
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
fun routeKey(a: String, b: String): String = if (a <= b) "$a-$b" else "$b-$a"

data class YearSelection(val years: List<StatsYear>, val active: StatsYear, val flights: List<FlightEntity>)

private fun FlightEntity.departureLocal(airports: (String) -> Airport?) =
    departureScheduled.atZone(airports(fromIata)?.zone ?: ZoneOffset.UTC)

/**
 * Flown flights for the chosen year chip (local departure year at the origin airport). Chips list
 * years newest first, then All time; no choice yet, or a year with nothing flown, means the newest year.
 * Shared by Stats and Map.
 */
fun selectFlown(all: List<FlightEntity>, selected: StatsYear?, now: Instant, airports: (String) -> Airport?): YearSelection {
    val flown = all.filter { it.isFlown(now) }
    fun FlightEntity.year() = departureLocal(airports).year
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
    if (flights.isEmpty()) return StatsUiState(loading = false, years = years, selected = active)

    val km = flights.sumOf { it.distanceKm.toLong() }
    val inAir = flights.fold(Duration.ZERO) { acc, f -> acc + f.airTime() }
    fun rows(kind: StatsKind) = breakdown(flights, kind, airports)
    val byDistance = flights.sortedWith(compareBy<FlightEntity> { it.distanceKm }.thenBy { it.departureScheduled })
    fun FlightEntity.record() = RecordFlight(id, distanceKm, fromIata, toIata, airTime())
    val airportRows = rows(StatsKind.Airports)
    val airlineRows = rows(StatsKind.Airlines)
    val countryRows = rows(StatsKind.Countries)
    val aircraftRows = rows(StatsKind.Aircraft)
    fun List<BreakdownRow>.top() = take(limit).map { Ranked(it.label, it.flights) }

    // Chart: months of the chosen year, or every year from the first to the last for All time.
    val local = flights.map { it to it.departureLocal(airports) }
    val chart = if (active.year != null) {
        val perMonth = local.groupingBy { it.second.monthValue }.eachCount()
        (1..12).map { ChartBar(it, perMonth[it] ?: 0) }
    } else {
        val perYear = local.groupingBy { it.second.year }.eachCount()
        (perYear.keys.min()..perYear.keys.max()).map { ChartBar(it, perYear[it] ?: 0) }
    }
    val top = chart.maxWith(compareBy<ChartBar> { it.flights }.thenByDescending { it.label })
    val busiest = if (active.year != null) {
        Busiest(active.year, top.label, top.flights, local.filter { it.second.monthValue == top.label }.sumOf { it.first.distanceKm.toLong() })
    } else {
        Busiest(top.label, null, top.flights, local.filter { it.second.year == top.label }.sumOf { it.first.distanceKm.toLong() })
    }

    return StatsUiState(
        loading = false,
        years = years,
        selected = active,
        flights = flights.size,
        km = km,
        aroundEarth = km / EARTH_CIRCUMFERENCE_KM,
        inAir = inAir,
        airports = airportRows.size,
        airlines = airlineRows.size,
        countries = countryRows.size,
        aircraftTypes = aircraftRows.size,
        chart = chart,
        topRoutes = rows(StatsKind.Routes).take(limit - 1).map { r ->
            val (a, b) = r.key.split('-')
            RouteRank(a, b, flights.first { routeKey(it.fromIata, it.toIata) == r.key }.distanceKm, r.flights)
        },
        topAirports = airportRows.top(),
        topAirlines = airlineRows.top(),
        topCountries = countryRows.top(),
        topAircraft = aircraftRows.top(),
        longest = byDistance.last().record(),
        shortest = byDistance.first().takeIf { flights.size > 1 }?.record(),
        longestTime = flights.maxWith(compareBy<FlightEntity> { it.airTime() }.thenBy { it.departureScheduled }).record(),
        busiest = busiest,
        averageTime = inAir.dividedBy(flights.size.toLong()),
        averageKm = (km / flights.size).toInt(),
    )
}
