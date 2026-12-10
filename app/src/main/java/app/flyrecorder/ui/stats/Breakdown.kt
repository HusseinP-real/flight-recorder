package app.flyrecorder.ui.stats

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import java.time.Duration
import java.time.Instant

/** What a Stats tile, list or detail page breaks flights down by. */
enum class StatsKind { Airports, Airlines, Routes, Countries, Aircraft }

enum class BreakdownSort { Flights, Distance, Time }

/**
 * One airport, airline, route, country or aircraft type with what was flown on it. [key] identifies it
 * (IATA code, route key "MEL-SYD", country code, aircraft name in upper case); [label] is the raw
 * display name: the same as the key except for aircraft, which keep the first spelling seen.
 */
data class BreakdownRow(val key: String, val label: String, val flights: Int, val km: Long, val inAir: Duration)

/** The keys a flight counts towards for [kind]; a flight within one country counts once for it. */
fun FlightEntity.statsKeys(kind: StatsKind, airports: (String) -> Airport?): List<String> = when (kind) {
    StatsKind.Airports -> listOf(fromIata, toIata).distinct()
    StatsKind.Airlines -> listOf(airlineIata.uppercase())
    StatsKind.Routes -> listOf(routeKey(fromIata, toIata))
    StatsKind.Countries -> listOfNotNull(airports(fromIata)?.countryCode, airports(toIata)?.countryCode).distinct()
    StatsKind.Aircraft -> listOfNotNull(aircraft?.trim()?.ifEmpty { null }?.uppercase())
}

/** Every [kind] in [flights], ranked by [sort] (ties: more flights, then key). */
fun breakdown(
    flights: List<FlightEntity>,
    kind: StatsKind,
    airports: (String) -> Airport?,
    sort: BreakdownSort = BreakdownSort.Flights,
): List<BreakdownRow> {
    val groups = LinkedHashMap<String, MutableList<FlightEntity>>()
    val spelling = HashMap<String, String>()
    for (f in flights) for (k in f.statsKeys(kind, airports)) {
        groups.getOrPut(k) { mutableListOf() } += f
        if (kind == StatsKind.Aircraft) spelling.putIfAbsent(k, f.aircraft!!.trim())
    }
    val rows = groups.map { (k, list) ->
        BreakdownRow(
            key = k,
            label = spelling[k] ?: k,
            flights = list.size,
            km = list.sumOf { it.distanceKm.toLong() },
            inAir = list.fold(Duration.ZERO) { acc, f -> acc + f.airTime() },
        )
    }
    val primary: Comparator<BreakdownRow> = when (sort) {
        BreakdownSort.Flights -> compareByDescending { it.flights }
        BreakdownSort.Distance -> compareByDescending { it.km }
        BreakdownSort.Time -> compareByDescending { it.inAir }
    }
    return rows.sortedWith(primary.thenByDescending { it.flights }.thenBy { it.key })
}

/** What else was flown with one airport, airline, route, country or aircraft type. */
data class StatsDetail(
    val kind: StatsKind,
    val key: String,
    val label: String,
    val flights: Int,
    val km: Long,
    val inAir: Duration,
    /** Share of all flights in the chosen year, 0..1. */
    val share: Double,
    /** 1-based place among all of this kind, by flights. */
    val rank: Int,
    val of: Int,
    /** Breakdowns of these flights by other kinds, e.g. an airline's routes and aircraft. */
    val related: List<Pair<StatsKind, List<BreakdownRow>>>,
    /** Routes only: each direction, keyed "SYD-MEL" for SYD → MEL. */
    val directions: List<BreakdownRow>,
    /** Its flights, newest first. */
    val flightList: List<FlightEntity>,
    val year: StatsYear,
)

/** Which breakdowns a detail page shows, in order. */
fun relatedKinds(kind: StatsKind): List<StatsKind> = when (kind) {
    StatsKind.Airports -> listOf(StatsKind.Routes, StatsKind.Airlines)
    StatsKind.Airlines -> listOf(StatsKind.Routes, StatsKind.Aircraft)
    StatsKind.Routes -> listOf(StatsKind.Airlines, StatsKind.Aircraft)
    StatsKind.Countries -> listOf(StatsKind.Airports, StatsKind.Airlines)
    StatsKind.Aircraft -> listOf(StatsKind.Airlines, StatsKind.Routes)
}

/** The detail page for [key] of [kind] in the chosen year, or null if nothing matches. */
fun buildStatsDetail(
    all: List<FlightEntity>,
    year: StatsYear,
    kind: StatsKind,
    key: String,
    now: Instant,
    airports: (String) -> Airport?,
): StatsDetail? {
    val sel = selectFlown(all, year, now, airports)
    val rows = breakdown(sel.flights, kind, airports)
    val index = rows.indexOfFirst { it.key == key }
    if (index < 0) return null
    val row = rows[index]
    val mine = sel.flights.filter { key in it.statsKeys(kind, airports) }
    val related = relatedKinds(kind).map { other ->
        var list = breakdown(mine, other, airports)
        // A country's airports: only those in that country, not the ones flown to from there.
        if (kind == StatsKind.Countries && other == StatsKind.Airports) list = list.filter { airports(it.key)?.countryCode == key }
        other to list
    }.filter { it.second.isNotEmpty() }
    val directions = if (kind == StatsKind.Routes) {
        mine.groupBy { "${it.fromIata}-${it.toIata}" }
            .map { (k, l) -> BreakdownRow(k, k, l.size, l.sumOf { it.distanceKm.toLong() }, l.fold(Duration.ZERO) { a, f -> a + f.airTime() }) }
            .sortedWith(compareByDescending<BreakdownRow> { it.flights }.thenBy { it.key })
    } else emptyList()
    return StatsDetail(
        kind = kind,
        key = key,
        label = row.label,
        flights = row.flights,
        km = row.km,
        inAir = row.inAir,
        share = row.flights.toDouble() / sel.flights.size,
        rank = index + 1,
        of = rows.size,
        related = related,
        directions = directions,
        flightList = mine.sortedByDescending { it.departureScheduled },
        year = sel.active,
    )
}
