package app.flyrecorder.ui.theme

import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.brand.AirlineBrandColors
import app.flyrecorder.model.FlightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

class AirlineThemingTest {
    private val now = Instant.parse("2026-12-11T00:00:00Z")

    private fun flight(airline: String, departsInHours: Long, status: FlightStatus = FlightStatus.Scheduled) = FlightEntity(
        airlineIata = airline, flightNumber = "1", fromIata = "SYD", toIata = "MEL",
        departureScheduled = now + Duration.ofHours(departsInHours),
        arrivalScheduled = now + Duration.ofHours(departsInHours + 2),
        distanceKm = 705, status = status,
    )

    private val flights = listOf(
        flight("VA", -48), // flown
        flight("JQ", 72),
        flight("QF", 24),
        flight("CA", 12, FlightStatus.Cancelled),
    )

    @Test fun nextFlightIsTheSoonestStillToCome() {
        assertEquals("QF", AirlineTheming.nextFlight(flights, now)?.airlineIata)
        // Still in the air counts: it hasn't landed.
        assertEquals("NZ", AirlineTheming.nextFlight(listOf(flight("NZ", -1)), now)?.airlineIata)
        assertNull(AirlineTheming.nextFlight(listOf(flight("VA", -48)), now))
    }

    @Test fun wholeAppFollowsTheNextFlightOnly() {
        assertEquals("QF", AirlineTheming.appAirline(AirlineColourMode.WholeApp, flights, now))
        assertNull(AirlineTheming.appAirline(AirlineColourMode.FlightPages, flights, now))
        assertNull(AirlineTheming.appAirline(AirlineColourMode.Off, flights, now))
        assertNull(AirlineTheming.appAirline(AirlineColourMode.WholeApp, emptyList(), now))
    }

    @Test fun flightPagesUseTheirOwnAirlineUnlessOff() {
        assertEquals("VA", AirlineTheming.pageAirline(AirlineColourMode.FlightPages, "VA"))
        assertEquals("VA", AirlineTheming.pageAirline(AirlineColourMode.WholeApp, "VA"))
        assertNull(AirlineTheming.pageAirline(AirlineColourMode.Off, "VA"))
        assertNull(AirlineTheming.pageAirline(AirlineColourMode.FlightPages, ""))
    }

    @Test fun greyBrandsKeepTheUserTheme() {
        assertNotNull(AirlineTheming.usableSeed(AirlineBrandColors["QF"]))
        assertNull(AirlineTheming.usableSeed(AirlineBrandColors["NZ"])) // black
        assertNull(AirlineTheming.usableSeed(AirlineBrandColors["OZ"])) // grey
        assertNull(AirlineTheming.usableSeed(null))
    }

    @Test fun tableKeysAreCaseInsensitive() {
        assertEquals(AirlineBrandColors["QF"], AirlineBrandColors["qf"])
        assertNull(AirlineBrandColors["XX"])
    }
}
