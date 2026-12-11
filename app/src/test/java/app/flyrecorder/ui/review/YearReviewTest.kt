package app.flyrecorder.ui.review

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.model.FlightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class YearReviewTest {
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

    private val flights = listOf(
        flight("SYD", "MEL", "2025-03-01T00:00:00Z", 95, 705), // earlier year: SYD and MEL aren't new in 2026
        // 2026. Times are UTC; Sydney is UTC+11 in summer, +10 in winter.
        flight("SYD", "MEL", "2026-01-10T20:30:00Z", 95, 705, aircraft = "737-800"), // 07:30 local, 11 Jan
        flight("MEL", "SYD", "2026-01-12T08:00:00Z", 90, 705, airline = "VA", aircraft = "737-800"),
        flight("SYD", "HND", "2026-05-04T23:00:00Z", 600, 7_818, aircraft = "A330-300"), // 09:00 local
        flight("HND", "SYD", "2026-05-18T11:55:00Z", 585, 7_818, aircraft = "A330-300"), // 20:55 Tokyo: overnight
        flight("SYD", "PER", "2026-08-01T22:00:00Z", 300, 3_277),
        // Not counted: cancelled, and not flown yet.
        flight("SYD", "LAX", "2026-06-01T00:00:00Z", 840, 12_051, status = FlightStatus.Cancelled),
        flight("SYD", "AKL", "2026-12-20T00:00:00Z", 180, 2_160, status = FlightStatus.Scheduled),
    )

    private fun review(year: Int = 2026) = buildYearReview(flights, year, now) { Airports[it] }

    @Test fun totals() {
        val r = review()!!
        assertEquals(5, r.flights)
        assertEquals(705L * 2 + 7_818 * 2 + 3_277, r.km)
        assertEquals(Duration.ofMinutes(95 + 90 + 600 + 585 + 300), r.inAir)
        assertEquals(listOf("SYD", "MEL", "HND", "PER"), r.airports)
        assertEquals(listOf("AU", "JP"), r.countries)
        assertEquals(r.km / 40_075.0, r.aroundEarth, 1e-9)
    }

    @Test fun newAirportsAreOnesNeverVisitedBefore() {
        assertEquals(listOf("HND", "PER"), review()!!.newAirports)
    }

    @Test fun favouritesAndLongest() {
        val r = review()!!
        assertEquals("QF", r.topAirline!!.key)
        assertEquals(4, r.topAirline!!.flights)
        // MEL–SYD and HND–SYD both have 2 flights: the longer one wins.
        assertEquals(ReviewRoute("HND", "SYD", 2, 7_818), r.topRoute)
        assertEquals("737-800", r.topAircraft!!.label)
        assertEquals(7_818, r.longest.km)
        assertEquals(LocalDate.of(2026, 5, 5), r.longest.date) // first of the two equal flights, by air time: the 600-minute one
    }

    @Test fun rhythm() {
        val r = review()!!
        assertEquals(5, r.busiest.month)
        assertEquals(2, r.busiest.flights)
        assertEquals(7_818L * 2, r.busiest.km)
        assertEquals(12, r.monthKm.size)
        assertEquals(705L * 2, r.monthKm[0])
        assertEquals(ReviewEarliest(LocalTime.of(7, 30), "SYD", "MEL"), r.earliest)
        assertEquals(1, r.overnight)
    }

    @Test fun yearWithNothingFlownHasNoReview() {
        assertNull(review(2019))
    }
}
