package app.flyrecorder.data.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class FlightLookupTest {
    private val qf1 = javaClass.getResource("/lookup/aviationstack-qf1.json")!!.readText()

    @Test fun keepsOwnLegsAndDropsCodeshares() {
        val r = FlightLookup.parseFlights(qf1, "QF1") as LookupResult.Found
        assertEquals(setOf("SYD" to "SIN", "SIN" to "LHR"), r.legs.map { it.from to it.to }.toSet())
    }

    @Test fun timesAreLocalWallClock() {
        val r = FlightLookup.parseFlights(qf1, "QF1") as LookupResult.Found
        val syd = r.legs.single { it.from == "SYD" }
        assertEquals(LocalDateTime.of(2026, 12, 5, 16, 30), syd.departure)
        assertEquals(LocalDateTime.of(2026, 12, 5, 21, 35), syd.arrival)
        assertEquals("1", syd.departureTerminal)
    }

    @Test fun otherDayKeepsTimesButDropsGate() {
        val found = FlightLookup.parseFlights(qf1, "QF1")
        val r = FlightLookup.pickForDate(found, LocalDate.of(2026, 12, 20)) as LookupResult.Found
        val syd = r.legs.single { it.from == "SYD" }
        assertEquals(LocalDateTime.of(2026, 12, 20, 16, 30), syd.departure)
        assertEquals(LocalDateTime.of(2026, 12, 20, 21, 35), syd.arrival)
        assertNull(syd.gate)
        // Same day: the gate is kept.
        val today = FlightLookup.pickForDate(found, LocalDate.of(2026, 12, 5)) as LookupResult.Found
        assertEquals("9", today.legs.single { it.from == "SYD" }.gate)
    }

    @Test fun emptyAndErrorResponses() {
        assertEquals(LookupResult.NotFound, FlightLookup.parseFlights("""{"pagination":{},"data":[]}""", "QF9"))
        val e = FlightLookup.parseFlights("""{"error":{"code":"usage_limit_reached","message":"Your monthly usage limit has been reached."}}""", "QF1")
        assertTrue(e is LookupResult.Failed && e.reason == "usage_limit_reached")
    }

    @Test fun peekCachedReadsMemoryOnlyAndShiftsDate() {
        val lookup = FlightLookup("")
        assertTrue(lookup.peekCached("QF1", LocalDate.of(2026, 12, 20)).isEmpty())
        val found = FlightLookup.parseFlights(qf1, "QF1")
        lookup.putCachedForTest("QF1", found)
        val legs = lookup.peekCached("qf1", LocalDate.of(2026, 12, 20))
        assertEquals(2, legs.size)
        val syd = legs.single { it.from == "SYD" }
        assertEquals(LocalDateTime.of(2026, 12, 20, 16, 30), syd.departure)
        assertNull(syd.gate)
    }
}
