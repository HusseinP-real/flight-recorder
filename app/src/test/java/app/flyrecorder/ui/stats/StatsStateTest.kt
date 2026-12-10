package app.flyrecorder.ui.stats

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.model.FlightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StatsStateTest {
    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private var nextId = 1L

    private fun flight(
        from: String, to: String, dep: String, minutes: Long, km: Int,
        airline: String = "QF", aircraft: String? = null, status: FlightStatus = FlightStatus.Landed,
    ): FlightEntity {
        val d = Instant.parse(dep)
        return FlightEntity(
            id = nextId++, airlineIata = airline, flightNumber = "1", fromIata = from, toIata = to,
            departureScheduled = d, arrivalScheduled = d.plus(Duration.ofMinutes(minutes)),
            distanceKm = km, aircraft = aircraft, status = status,
        )
    }

    private val history = listOf(
        flight("SYD", "MEL", "2026-03-01T20:00:00Z", 95, 705, aircraft = "Boeing 737-800"),
        flight("MEL", "SYD", "2026-03-04T08:00:00Z", 90, 705, aircraft = "boeing 737-800"),
        flight("SYD", "MEL", "2026-06-01T20:00:00Z", 95, 705, airline = "VA"),
        flight("SYD", "LAX", "2025-07-01T00:00:00Z", 840, 12_051, aircraft = "Airbus A380-800"),
        // Excluded: cancelled, and not flown yet.
        flight("SYD", "BNE", "2026-04-01T00:00:00Z", 90, 750, status = FlightStatus.Cancelled),
        flight("SYD", "PER", "2026-12-20T00:00:00Z", 300, 3_290, status = FlightStatus.Scheduled),
    )

    private fun build(year: Int? = null, flights: List<FlightEntity> = history) =
        buildStatsState(flights, StatsYear(year), now, { Airports[it] })

    @Test fun allTimeTotalsSkipCancelledAndUpcoming() {
        val s = build()
        assertEquals(4, s.flights)
        assertEquals(705L * 3 + 12_051, s.km)
        assertEquals(Duration.ofMinutes(95 + 90 + 95 + 840), s.inAir)
        assertEquals(3, s.airports) // SYD MEL LAX
        assertEquals(2, s.airlines)
        assertEquals(2, s.countries) // AU, US
        assertEquals(2, s.aircraftTypes) // 737 spelled twice counts once
        assertEquals(14_166 / EARTH_CIRCUMFERENCE_KM, s.aroundEarth, 1e-9)
    }

    @Test fun yearChipsNewestFirstThenAllTime() {
        val s = build()
        assertEquals(listOf(StatsYear(2026), StatsYear(2025), StatsYear(null)), s.years)
    }

    @Test fun yearFilterAndFallback() {
        val y2025 = build(2025)
        assertEquals(1, y2025.flights)
        assertEquals(12_051L, y2025.km)
        // A year with nothing flown falls back to the newest year.
        val missing = build(2019)
        assertEquals(StatsYear(2026), missing.selected)
        assertEquals(3, missing.flights)
    }

    @Test fun topListsMergeDirectionsAndRankByCount() {
        val s = build()
        assertEquals(RouteRank("MEL", "SYD", 705, 3), s.topRoutes.first())
        assertEquals(Ranked("SYD", 4), s.topAirports.first())
        assertEquals(listOf(Ranked("QF", 3), Ranked("VA", 1)), s.topAirlines)
        assertEquals(listOf(Ranked("Boeing 737-800", 2), Ranked("Airbus A380-800", 1)), s.topAircraft)
    }

    @Test fun recordsLongestAndShortest() {
        val s = build()
        assertEquals(12_051, s.longest!!.km)
        assertEquals("LAX", s.longest!!.toIata)
        assertEquals(705, s.shortest!!.km)
        // One flight: it's the longest, and there's no separate shortest.
        val one = build(2025)
        assertEquals(12_051, one.longest!!.km)
        assertNull(one.shortest)
    }

    @Test fun emptyLogbook() {
        val s = build(flights = emptyList())
        assertEquals(listOf(StatsYear(null)), s.years)
        assertEquals(0, s.flights)
        assertNull(s.longest)
    }

    @Test fun actualTimesWinForAirTime() {
        val f = flight("SYD", "MEL", "2026-03-01T20:00:00Z", 95, 705).copy(
            departureActual = Instant.parse("2026-03-01T20:30:00Z"),
            arrivalActual = Instant.parse("2026-03-01T21:50:00Z"),
        )
        assertEquals(Duration.ofMinutes(80), f.airTime())
    }

    @Test fun chartIsMonthsForAYearAndYearsForAllTime() {
        val y = build(2026)
        assertEquals(12, y.chart.size)
        assertEquals(2, y.chart[2].flights) // March
        assertEquals(1, y.chart[5].flights) // June
        assertEquals(Busiest(2026, 3, 2, 1_410), y.busiest)
        val all = build()
        assertEquals(listOf(ChartBar(2025, 1), ChartBar(2026, 3)), all.chart)
        assertEquals(Busiest(2026, null, 3, 2_115), all.busiest)
    }

    @Test fun moreRecords() {
        val s = build()
        assertEquals("LAX", s.longestTime!!.toIata)
        assertEquals(Duration.ofMinutes(840), s.longestTime!!.duration)
        assertEquals(Duration.ofMinutes((95 + 90 + 95 + 840) / 4), s.averageTime)
        assertEquals(14_166 / 4, s.averageKm)
        assertEquals(listOf(Ranked("AU", 4), Ranked("US", 1)), s.topCountries)
    }

    @Test fun breakdownSortsByTheChosenMeasure() {
        val flown = history.take(4)
        val byFlights = breakdown(flown, StatsKind.Airlines, { Airports[it] })
        assertEquals(listOf("QF", "VA"), byFlights.map { it.key })
        assertEquals(705L * 2 + 12_051, byFlights.first().km)
        val routesByKm = breakdown(flown, StatsKind.Routes, { Airports[it] }, BreakdownSort.Distance)
        assertEquals(listOf("LAX-SYD", "MEL-SYD"), routesByKm.map { it.key })
        val aircraft = breakdown(flown, StatsKind.Aircraft, { Airports[it] })
        assertEquals("Boeing 737-800", aircraft.first().label) // first spelling seen
        assertEquals(2, aircraft.first().flights)
    }

    @Test fun routeDetailHasDirectionsAirlinesAndFlights() {
        val d = buildStatsDetail(history, StatsYear(null), StatsKind.Routes, "MEL-SYD", now, { Airports[it] })!!
        assertEquals(3, d.flights)
        assertEquals(1, d.rank)
        assertEquals(0.75, d.share, 1e-9)
        assertEquals(listOf("SYD-MEL" to 2, "MEL-SYD" to 1), d.directions.map { it.key to it.flights })
        assertEquals(listOf(StatsKind.Airlines, StatsKind.Aircraft), d.related.map { it.first })
        assertEquals(listOf("QF", "VA"), d.related.first().second.map { it.key })
        // Newest first.
        assertEquals(Instant.parse("2026-06-01T20:00:00Z"), d.flightList.first().departureScheduled)
    }

    @Test fun countryDetailListsOnlyItsOwnAirports() {
        val d = buildStatsDetail(history, StatsYear(null), StatsKind.Countries, "US", now, { Airports[it] })!!
        assertEquals(1, d.flights)
        assertEquals(listOf("LAX"), d.related.first { it.first == StatsKind.Airports }.second.map { it.key })
    }

    @Test fun detailForSomethingNotFlownIsNull() {
        assertNull(buildStatsDetail(history, StatsYear(2025), StatsKind.Airlines, "VA", now, { Airports[it] }))
    }
}
