package app.flyrecorder.ui.home

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.SampleFlights
import app.flyrecorder.data.greatCircleKm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class HomeStateTest {
    private val sydney = ZoneId.of("Australia/Sydney")
    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private val formats = Locale.forLanguageTag("en-AU").let { l ->
        HomeFormats(
            date = DateTimeFormatter.ofPattern("EEE, d MMM", l),
            day = DateTimeFormatter.ofPattern("dd", l),
            month = DateTimeFormatter.ofPattern("LLL", l),
            time = DateTimeFormatter.ofPattern("HH:mm", l),
            weekdayTime = DateTimeFormatter.ofPattern("EEE HH:mm", l),
        )
    }
    private val flights = SampleFlights.create(now).mapIndexed { i, f -> f.copy(id = i + 1L) }

    private fun state(filter: HomeFilter = HomeFilter.All) = buildHomeState(flights, filter, now, sydney, formats)

    @Test fun splitsUpcomingAndHistoryByYear() {
        val s = state()
        assertEquals(listOf("QF401", "VA327"), s.upcoming.map { it.flightCode })
        assertEquals(listOf(2026, 2025), s.history.map { it.year })
        assertEquals(15, s.history[0].flights.size)
        assertEquals("QF575", s.history[0].flights.first().flightCode) // newest first
        assertEquals(13L, s.nextTripInDays)
    }

    @Test fun upcomingCardShowsLocalTimesAndDuration() {
        val qf401 = state().upcoming.first()
        assertEquals("06:00", qf401.departureTime)
        assertEquals("07:35", qf401.arrivalTime)
        assertEquals(95L, qf401.duration.toMinutes())
        assertEquals("Sydney T3", qf401.fromPlace)
    }

    @Test fun filtersOfferYearsAndRegions() {
        val f = state().filters
        assertEquals(
            listOf(HomeFilter.All, HomeFilter.Upcoming, HomeFilter.Year(2026), HomeFilter.Year(2025), HomeFilter.International, HomeFilter.Domestic),
            f,
        )
    }

    @Test fun internationalFilterKeepsOnlyCrossBorderFlights() {
        val s = state(HomeFilter.International)
        val all = s.upcoming + s.history.flatMap { it.flights }
        assertTrue(all.isNotEmpty())
        assertTrue(all.all { Airports[it.fromIata]!!.countryCode != "AU" || Airports[it.toIata]!!.countryCode != "AU" })
    }

    @Test fun upcomingFilterHidesHistory() {
        val s = state(HomeFilter.Upcoming)
        assertTrue(s.history.isEmpty())
        assertEquals(2, s.upcoming.size)
    }

    @Test fun unknownFilterFallsBackToAll() {
        assertEquals(HomeFilter.All, state(HomeFilter.Year(1999)).selected)
    }

    @Test fun sydneyPerthDistanceIsPlausible() {
        val km = greatCircleKm(Airports["SYD"]!!, Airports["PER"]!!)
        assertTrue("was $km", km in 3270..3310)
    }

    @Test fun emptyLogbook() {
        val s = buildHomeState(emptyList<FlightEntity>(), HomeFilter.All, now, sydney, formats)
        assertEquals(false, s.hasAnyFlights)
        assertEquals(null, s.nextTripInDays)
    }
}
