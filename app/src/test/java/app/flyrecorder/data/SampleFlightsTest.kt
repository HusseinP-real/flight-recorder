package app.flyrecorder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SampleFlightsTest {
    private val now = Instant.parse("2026-12-05T00:00:00Z")

    @Test fun loadsAllIntoEmptyLogbook() {
        assertEquals(SampleFlights.create(now).size, SampleFlights.toAdd(emptyList(), now).size)
    }

    @Test fun loadingTwiceAddsNothing() {
        val first = SampleFlights.toAdd(emptyList(), now)
        assertTrue(SampleFlights.toAdd(first, now).isEmpty())
    }

    @Test fun keepsOwnFlightsAndSkipsMatchingOnes() {
        val mine = SampleFlights.create(now).take(3)
        assertEquals(SampleFlights.create(now).size - 3, SampleFlights.toAdd(mine, now).size)
    }
}
