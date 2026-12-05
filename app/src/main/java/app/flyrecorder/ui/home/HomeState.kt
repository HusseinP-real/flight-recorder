package app.flyrecorder.ui.home

import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airport
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.model.FlightStatus
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

sealed interface HomeFilter {
    data object All : HomeFilter
    data object Upcoming : HomeFilter
    data class Year(val year: Int) : HomeFilter
    data object International : HomeFilter
    data object Domestic : HomeFilter
}

/** Display-ready flight. All strings are already localised/formatted. */
data class FlightItem(
    val id: Long,
    val airlineIata: String,
    val airlineName: String,
    val flightCode: String,
    val fromIata: String,
    val toIata: String,
    val fromPlace: String,
    val toPlace: String,
    val departureTime: String,
    val arrivalTime: String,
    val dateLabel: String,
    val day: String,
    val month: String,
    val weekdayTime: String,
    val duration: Duration,
    val aircraft: String?,
    val terminal: String?,
    val gate: String?,
    val seat: String?,
    val distanceKm: Int,
    val status: FlightStatus,
)

data class YearSection(val year: Int, val flights: List<FlightItem>, val totalKm: Int)

data class HomeUiState(
    val loading: Boolean = true,
    val hasAnyFlights: Boolean = false,
    val filters: List<HomeFilter> = listOf(HomeFilter.All),
    val selected: HomeFilter = HomeFilter.All,
    /** Days until the next departure (0 = today), or null with nothing upcoming. */
    val nextTripInDays: Long? = null,
    val upcoming: List<FlightItem> = emptyList(),
    val history: List<YearSection> = emptyList(),
)

/** Locale-dependent formatters; built from Android skeletons in the app, fixed patterns in tests. */
data class HomeFormats(
    val date: DateTimeFormatter,
    val day: DateTimeFormatter,
    val month: DateTimeFormatter,
    val time: DateTimeFormatter,
    val weekdayTime: DateTimeFormatter,
)

private fun Airport?.isAustralian() = this?.countryCode == "AU"

fun FlightEntity.isDomestic(): Boolean = Airports[fromIata].isAustralian() && Airports[toIata].isAustralian()

/** Calendar year of the departure in the departure airport's local time. */
private fun FlightEntity.departureLocal(): ZonedDateTime =
    departureScheduled.atZone(Airports[fromIata]?.zone ?: ZoneId.of("UTC"))

fun buildHomeState(
    flights: List<FlightEntity>,
    selected: HomeFilter,
    now: Instant,
    userZone: ZoneId,
    formats: HomeFormats,
): HomeUiState {
    fun isUpcoming(f: FlightEntity) = (f.arrivalActual ?: f.arrivalScheduled) > now

    val years = flights.filterNot(::isUpcoming).map { it.departureLocal().year }.distinct().sortedDescending()
    val filters = buildList {
        add(HomeFilter.All)
        add(HomeFilter.Upcoming)
        years.forEach { add(HomeFilter.Year(it)) }
        if (flights.any { !it.isDomestic() }) add(HomeFilter.International)
        if (flights.any { it.isDomestic() }) add(HomeFilter.Domestic)
    }
    val active = if (selected in filters) selected else HomeFilter.All

    val visible = flights.filter {
        when (active) {
            HomeFilter.All, HomeFilter.Upcoming -> true
            is HomeFilter.Year -> it.departureLocal().year == active.year
            HomeFilter.International -> !it.isDomestic()
            HomeFilter.Domestic -> it.isDomestic()
        }
    }
    val (upcoming, past) = visible.partition(::isUpcoming)

    val nextDeparture = flights.filter(::isUpcoming).minOfOrNull { it.departureScheduled }
    val nextTripInDays = nextDeparture?.let {
        ChronoUnit.DAYS.between(now.atZone(userZone).toLocalDate(), it.atZone(userZone).toLocalDate()).coerceAtLeast(0)
    }

    val history = if (active == HomeFilter.Upcoming) emptyList() else past
        .sortedByDescending { it.departureScheduled }
        .groupBy { it.departureLocal().year }
        .map { (year, list) -> YearSection(year, list.map { it.toItem(formats) }, list.sumOf { it.distanceKm }) }

    return HomeUiState(
        loading = false,
        hasAnyFlights = flights.isNotEmpty(),
        filters = filters,
        selected = active,
        nextTripInDays = nextTripInDays,
        upcoming = upcoming.sortedBy { it.departureScheduled }.map { it.toItem(formats) },
        history = history,
    )
}

private fun FlightEntity.toItem(f: HomeFormats): FlightItem {
    val from = Airports[fromIata]
    val to = Airports[toIata]
    val dep = departureScheduled.atZone(from?.zone ?: ZoneId.of("UTC"))
    val arr = arrivalScheduled.atZone(to?.zone ?: ZoneId.of("UTC"))
    fun place(a: Airport?, iata: String, terminal: String?) =
        listOfNotNull(a?.city ?: iata, terminal?.let { if (it.first().isDigit()) "T$it" else it }).joinToString(" ")
    return FlightItem(
        id = id,
        airlineIata = airlineIata,
        airlineName = Airlines.name(airlineIata),
        flightCode = flightCode,
        fromIata = fromIata,
        toIata = toIata,
        fromPlace = place(from, fromIata, departureTerminal),
        toPlace = place(to, toIata, arrivalTerminal),
        departureTime = f.time.format(dep),
        arrivalTime = f.time.format(arr),
        dateLabel = f.date.format(dep),
        day = f.day.format(dep),
        month = f.month.format(dep),
        weekdayTime = f.weekdayTime.format(dep),
        duration = Duration.between(departureScheduled, arrivalScheduled),
        aircraft = aircraft,
        terminal = departureTerminal,
        gate = gate,
        seat = seat,
        distanceKm = distanceKm,
        status = status,
    )
}
