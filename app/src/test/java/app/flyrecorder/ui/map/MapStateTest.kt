package app.flyrecorder.ui.map

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.LandMask
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.ui.stats.StatsYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

class MapStateTest {
    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private var id = 1L
    private fun flight(from: String, to: String, dep: String, status: FlightStatus = FlightStatus.Landed) = Instant.parse(dep).let {
        FlightEntity(
            id = id++, airlineIata = "QF", flightNumber = "1", fromIata = from, toIata = to,
            departureScheduled = it, arrivalScheduled = it + Duration.ofHours(2), distanceKm = 1000, status = status,
        )
    }

    @Test fun centreMeridianAvoidsSplittingThePacific() {
        // SYD 151, LAX -118, HND 140: the empty band is the Atlantic/Europe side.
        val c = centerLongitude(listOf(151.2, -118.4, 139.8))
        assertTrue("centre $c should be in the Pacific", c > 150 || c < -150)
        // A tight cluster is centred on itself.
        assertEquals(148.0, centerLongitude(listOf(144.8, 151.2)), 0.1)
        assertEquals(151.2, centerLongitude(listOf(151.2)), 1e-9)
    }

    @Test fun mercatorRoundTrip() {
        val p = MercatorProjection(centerLon = 150.0)
        val ll = LatLon(-33.9, -118.4)
        val back = p.invert(p.project(ll))
        assertEquals(ll.lat, back.lat, 1e-9)
        assertEquals(ll.lon, back.lon, 1e-9)
        // LAX is east of a 150°E centre, not 268° west of it.
        assertTrue(p.project(ll).x > 0)
    }

    @Test fun greatCircleSydneyToLaBulgesTowardsTheEquator() {
        val path = greatCircle(LatLon(-33.9, 151.2), LatLon(33.9, -118.4))
        assertEquals(49, path.size)
        assertEquals(-33.9, path.first().lat, 1e-9)
        assertEquals(-118.4, path.last().lon, 1e-9)
        // The middle crosses the Pacific near the equator, east of the date line.
        val mid = path[24]
        assertTrue(abs(mid.lat) < 15)
        assertTrue(mid.lon < -150 || mid.lon > 170)
    }

    @Test fun fitKeepsAllPointsInsidePaddedArea() {
        val pts = listOf(WorldPoint(-0.2, 0.1), WorldPoint(0.6, -0.5))
        val v = fitViewport(pts, width = 1000.0, height = 800.0, padding = 50.0)
        pts.forEach {
            val sx = (it.x - v.center.x) * v.scale + 500
            val sy = (v.center.y - it.y) * v.scale + 400
            assertTrue(sx in 49.9..950.1 && sy in 49.9..750.1)
        }
        // One point: no division by zero, a sensible zoom.
        val single = fitViewport(listOf(WorldPoint(0.3, 0.3)), 1000.0, 800.0, 50.0)
        assertEquals(WorldPoint(0.3, 0.3), single.center)
        assertTrue(single.scale.isFinite())
    }

    @Test fun mapStateMergesRoutesAndCountsCountries() {
        val flights = listOf(
            flight("SYD", "MEL", "2026-03-01T00:00:00Z"),
            flight("MEL", "SYD", "2026-03-03T00:00:00Z"),
            flight("SYD", "HND", "2026-05-01T00:00:00Z"),
            flight("SYD", "BNE", "2026-06-01T00:00:00Z", status = FlightStatus.Cancelled),
            flight("SYD", "PER", "2026-12-20T00:00:00Z", status = FlightStatus.Scheduled),
        )
        val s = buildMapState(flights, StatsYear(null), now) { Airports[it] }
        assertEquals(listOf("SYD", "MEL", "HND"), s.airports.map { it.iata })
        assertEquals(3, s.airports.first().visits)
        assertEquals(2, s.routes.size)
        assertEquals(MapRoute("MEL", "SYD", 2, s.routes.last().path), s.routes.last()) // busiest last
        assertEquals(listOf(CountryRow("AU", 2, 3), CountryRow("JP", 1, 1)), s.countries)
        assertEquals(3000L, s.km)
    }

    @Test fun landMaskLooksUpCells() {
        // 4 × 2 grid of 90° cells: only the north-east cell (lon 0..90, lat 0..90) is land.
        val bytes = "LAND".toByteArray() + byteArrayOf(0, 4, 0, 2, 0b0010_0000, 0)
        val mask = LandMask.read(ByteArrayInputStream(bytes))
        assertTrue(mask.isLand(45.0, 45.0))
        assertTrue(mask.isLand(45.0, 45.0 + 360))
        assertFalse(mask.isLand(-45.0, 45.0))
        assertFalse(mask.isLand(45.0, -45.0))
    }
}
