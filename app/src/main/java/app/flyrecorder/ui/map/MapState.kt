package app.flyrecorder.ui.map

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.ui.stats.StatsYear
import app.flyrecorder.ui.stats.selectFlown
import java.time.Instant

data class MapAirport(val iata: String, val position: LatLon, val visits: Int)

/** A route flown in either direction, with its great-circle path. */
data class MapRoute(val a: String, val b: String, val flights: Int, val path: List<LatLon>)

data class CountryRow(val countryCode: String, val airports: Int, val flights: Int)

data class MapUiState(
    val loading: Boolean = true,
    val years: List<StatsYear> = emptyList(),
    val selected: StatsYear = StatsYear(null),
    val centerLon: Double = 135.0,
    val airports: List<MapAirport> = emptyList(),
    val routes: List<MapRoute> = emptyList(),
    val countries: List<CountryRow> = emptyList(),
    val km: Long = 0,
)

/** Map of flown flights for the chosen year: airports by visits, routes merged across directions. */
fun buildMapState(all: List<FlightEntity>, selected: StatsYear?, now: Instant, airports: (String) -> Airport?): MapUiState {
    val (years, active, flights) = selectFlown(all, selected, now, airports)
    val known = flights.filter { airports(it.fromIata) != null && airports(it.toIata) != null }
    fun pos(code: String) = airports(code)!!.let { LatLon(it.lat, it.lon) }

    val visits = known.flatMap { listOf(it.fromIata, it.toIata) }.groupingBy { it }.eachCount()
    val mapAirports = visits.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { MapAirport(it.key, pos(it.key), it.value) }

    val routes = known
        .groupBy { if (it.fromIata <= it.toIata) it.fromIata to it.toIata else it.toIata to it.fromIata }
        .map { (pair, list) -> MapRoute(pair.first, pair.second, list.size, greatCircle(pos(pair.first), pos(pair.second))) }
        .sortedBy { it.flights } // busiest drawn last, on top

    val countries = visits.keys.groupBy { airports(it)!!.countryCode }.map { (cc, codes) ->
        CountryRow(cc, codes.size, known.count { f -> f.fromIata in codes || f.toIata in codes })
    }.sortedWith(compareByDescending<CountryRow> { it.flights }.thenBy { it.countryCode })

    return MapUiState(
        loading = false,
        years = years,
        selected = active,
        centerLon = centerLongitude(mapAirports.map { it.position.lon }),
        airports = mapAirports,
        routes = routes,
        countries = countries,
        km = flights.sumOf { it.distanceKm.toLong() },
    )
}
