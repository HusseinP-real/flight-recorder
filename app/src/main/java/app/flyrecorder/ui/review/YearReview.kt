package app.flyrecorder.ui.review

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.ui.stats.BreakdownRow
import app.flyrecorder.ui.stats.EARTH_CIRCUMFERENCE_KM
import app.flyrecorder.ui.stats.StatsKind
import app.flyrecorder.ui.stats.StatsYear
import app.flyrecorder.ui.stats.airTime
import app.flyrecorder.ui.stats.breakdown
import app.flyrecorder.ui.stats.routeKey
import app.flyrecorder.ui.stats.selectFlown
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Average Earth–Moon distance, for the "of the way to the Moon" line. */
const val MOON_DISTANCE_KM = 384_400.0

/** A route on the year's map, airports in alphabetical order. */
data class ReviewRoute(val a: String, val b: String, val flights: Int, val km: Int)

data class ReviewFlight(
    val id: Long,
    val airlineIata: String,
    val flightNumber: String,
    val fromIata: String,
    val toIata: String,
    val date: LocalDate,
    val duration: Duration,
    val km: Int,
)

data class ReviewTop(val key: String, val label: String, val flights: Int, val km: Long)

/** The busiest [month] (1–12) by distance. */
data class ReviewMonth(val month: Int, val flights: Int, val km: Long)

data class ReviewEarliest(val time: LocalTime, val fromIata: String, val toIata: String)

/** Everything the year-in-review story shows for one year. */
data class YearReview(
    val year: Int,
    val flights: Int,
    val km: Long,
    val inAir: Duration,
    /** Airports in the order first visited this year. */
    val airports: List<String>,
    val countries: List<String>,
    /** Airports visited this year and never in an earlier year. */
    val newAirports: List<String>,
    val routes: List<ReviewRoute>,
    val longest: ReviewFlight,
    val topAirline: ReviewTop?,
    val topRoute: ReviewRoute?,
    val topAircraft: ReviewTop?,
    /** Distance flown in each month, January first. */
    val monthKm: List<Long>,
    val busiest: ReviewMonth,
    val earliest: ReviewEarliest,
    /** Flights in the air at local midnight (at the departure airport). */
    val overnight: Int,
) {
    val aroundEarth: Double get() = km / EARTH_CIRCUMFERENCE_KM
    val toMoon: Double get() = km / MOON_DISTANCE_KM
    val days: Double get() = inAir.toMinutes() / 1440.0
}

private fun FlightEntity.localDeparture(airports: (String) -> Airport?): ZonedDateTime =
    departureScheduled.atZone(airports(fromIata)?.zone ?: ZoneOffset.UTC)

private fun BreakdownRow.top() = ReviewTop(key, label, flights, km)

/** The review of [year], or null when nothing was flown that year (see [selectFlown] for what counts). */
fun buildYearReview(all: List<FlightEntity>, year: Int, now: Instant, airports: (String) -> Airport?): YearReview? {
    val (_, active, flights) = selectFlown(all, StatsYear(year), now, airports)
    if (active.year != year || flights.isEmpty()) return null
    val ordered = flights.sortedBy { it.departureScheduled }
    val earlier = selectFlown(all, StatsYear(null), now, airports).flights
        .filter { it.localDeparture(airports).year < year }
        .flatMap { listOf(it.fromIata, it.toIata) }
        .toSet()

    val visited = ordered.flatMap { listOf(it.fromIata, it.toIata) }.distinct()
    val routes = ordered.groupBy { routeKey(it.fromIata, it.toIata) }.map { (key, list) ->
        val (a, b) = key.split('-')
        ReviewRoute(a, b, list.size, list.first().distanceKm)
    }
    val longest = ordered.maxWith(compareBy<FlightEntity> { it.distanceKm }.thenBy { it.airTime() })
    val local = ordered.map { it to it.localDeparture(airports) }
    val monthKm = (1..12).map { m -> local.filter { it.second.monthValue == m }.sumOf { it.first.distanceKm.toLong() } }
    val busiestMonth = (1..12).maxWith(compareBy<Int> { monthKm[it - 1] }.thenByDescending { it })
    val (earliestFlight, earliestTime) = local.minWith(compareBy<Pair<FlightEntity, ZonedDateTime>> { it.second.toLocalTime() }.thenBy { it.first.departureScheduled })

    return YearReview(
        year = year,
        flights = ordered.size,
        km = ordered.sumOf { it.distanceKm.toLong() },
        inAir = ordered.fold(Duration.ZERO) { acc, f -> acc + f.airTime() },
        airports = visited,
        countries = visited.mapNotNull { airports(it)?.countryCode }.distinct(),
        newAirports = visited.filter { it !in earlier },
        routes = routes,
        longest = ReviewFlight(
            longest.id, longest.airlineIata, longest.flightNumber, longest.fromIata, longest.toIata,
            longest.localDeparture(airports).toLocalDate(), longest.airTime(), longest.distanceKm,
        ),
        topAirline = breakdown(ordered, StatsKind.Airlines, airports).firstOrNull()?.top(),
        // Most flights; a tie goes to the longer route.
        topRoute = routes.maxWithOrNull(compareBy<ReviewRoute> { it.flights }.thenBy { it.km }),
        topAircraft = breakdown(ordered, StatsKind.Aircraft, airports).firstOrNull()?.top(),
        monthKm = monthKm,
        busiest = ReviewMonth(busiestMonth, local.count { it.second.monthValue == busiestMonth }, monthKm[busiestMonth - 1]),
        earliest = ReviewEarliest(earliestTime.toLocalTime().withSecond(0).withNano(0), earliestFlight.fromIata, earliestFlight.toIata),
        overnight = local.count { (f, dep) -> dep.plus(f.airTime()).toLocalDate() != dep.toLocalDate() },
    )
}
