package app.flyrecorder.ui.detail

import app.flyrecorder.data.SampleFlights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class DetailStateTest {
    private val sydney = ZoneId.of("Australia/Sydney")
    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private val locale = Locale.forLanguageTag("en-AU")
    private val formats = DetailFormats(
        date = DateTimeFormatter.ofPattern("EEE, d MMM", locale),
        fullDate = DateTimeFormatter.ofPattern("d MMM yyyy", locale),
        time = DateTimeFormatter.ofPattern("HH:mm", locale),
    )
    private val flights = SampleFlights.create(now).mapIndexed { i, f -> f.copy(id = i + 1L) }
    private fun detail(code: String) =
        buildDetailState(flights.first { it.flightCode == code }, flights, now, sydney, formats).flight!!

    @Test fun upcomingFlightTimingAndZones() {
        val qf401 = detail("QF401")
        assertEquals(Timing.Departs(13), qf401.timing)
        assertEquals("06:00", qf401.departureTime)
        assertEquals("AEDT", qf401.departureZone)
        assertEquals("Kingsford Smith", qf401.fromAirport)
        assertEquals(SeatPosition.Window, qf401.seatPosition)
    }

    @Test fun cancelledFlightIsNotShownAsFlown() {
        val past = flights.first { it.departureScheduled < now }
        val cancelled = past.copy(status = app.flyrecorder.model.FlightStatus.Cancelled)
        val t = buildDetailState(cancelled, flights, now, sydney, formats).flight!!.timing
        assertTrue(t is Timing.Cancelled)
    }

    @Test fun flownBeforeCountsSameRegistration() {
        val fb = detail("QF401").flownBefore!!
        assertEquals(3, fb.times)
        assertEquals("SYD", fb.lastFrom)
        assertEquals("ADL", fb.lastTo)
        assertEquals("8 Nov 2026", fb.lastDate)
    }

    @Test fun pastFlightIsFlown() {
        val qf575 = flights.filter { it.flightCode == "QF575" }.maxBy { it.departureScheduled }
        val timing = buildDetailState(qf575, flights, now, sydney, formats).flight!!.timing
        assertEquals(Timing.Flown("Thu, 3 Dec"), timing)
        assertNull(detail("JQ771").flownBefore)
    }

    @Test fun seatPositions() {
        assertEquals(SeatPosition.Aisle, seatPosition("12C", "A320"))
        assertEquals(SeatPosition.Middle, seatPosition("12E", "737-800"))
        assertEquals(SeatPosition.Window, seatPosition("40K", "A330-300"))
        assertEquals(SeatPosition.Window, seatPosition("5D", "Dash 8-400"))
        assertNull(seatPosition(null, "A320"))
        assertNull(seatPosition("21F", null))
        assertEquals(SeatPosition.Window, seatPosition("3A", null))
    }

    @Test fun internationalZoneLabel() {
        val sq231 = detail("SQ231") // SIN → SYD on 2 Sep (Sydney on standard time)
        assertEquals("AEST", sq231.arrivalZone)
        assertTrue("was ${sq231.departureZone}", sq231.departureZone == "SGT" || sq231.departureZone == "GMT+8")
    }

    @Test fun missingFlight() {
        val s = buildDetailState(null, flights, now, sydney, formats)
        assertEquals(false, s.loading)
        assertNull(s.flight)
    }
}
