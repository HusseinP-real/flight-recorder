package app.flyrecorder.ui.map

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class MapDetailTest {
    @Test fun simplifyDropsPointsOnAStraightLine() {
        val line = floatArrayOf(0f, 0f, 1f, 0.0001f, 2f, 0f, 3f, -0.0001f, 4f, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 4f, 0f), simplifyLine(line, 0.01f), 0f)
    }

    @Test fun simplifyKeepsCorners() {
        val square = floatArrayOf(0f, 0f, 0.5f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 0f, 0.01f)
        val out = simplifyLine(square, 0.05f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 0f, 0.01f), out, 0f)
    }

    @Test fun zeroToleranceKeepsEverything() {
        val pts = floatArrayOf(0f, 0f, 1f, 0.0001f, 2f, 0f)
        assertArrayEquals(pts, simplifyLine(pts, 0f), 0f)
    }

    @Test fun detailRisesWithZoom() {
        val levels = listOf(200.0, 500.0, 2_000.0, 50_000.0).map { countryDetailLevel(it) }
        assertEquals(listOf(0, 1, 2, 3), levels)
        // Never past the last (full detail) level, however far in.
        assertEquals(CountryDetailTolerances.lastIndex, countryDetailLevel(1e9))
    }

    @Test fun landDotsMatchTheProjection() {
        val p = MercatorProjection(135.0)
        val land = { lat: Double, lon: Double -> lat < 0 && lon in 110.0..155.0 } // roughly Australia
        val step = 0.05
        val dots = landDots(-PI, PI, -1.0, 1.0, step, p.centerLon, land)
        assertTrue(dots.isNotEmpty())
        for (i in dots.indices step 2) {
            val ll = p.invert(WorldPoint(dots[i].toDouble(), dots[i + 1].toDouble()))
            assertTrue(land(ll.lat + 1e-6, ll.lon) || land(ll.lat - 1e-6, ll.lon))
        }
        // Same grid as checking every cell one by one.
        var expected = 0
        var gy = kotlin.math.floor(-1.0 / step) * step
        while (gy <= 1.0) {
            var gx = kotlin.math.floor(-PI / step) * step
            while (gx <= PI) {
                if (gx >= -PI) p.invert(WorldPoint(gx, gy)).let { if (land(it.lat, it.lon)) expected++ }
                gx += step
            }
            gy += step
        }
        assertEquals(expected, dots.size / 2)
    }
}
