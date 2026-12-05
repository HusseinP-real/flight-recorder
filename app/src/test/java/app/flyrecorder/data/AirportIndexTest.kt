package app.flyrecorder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

class AirportIndexTest {
    private val index by lazy {
        val file = File("src/main/assets/airports.tsv")
        AirportIndex(file.bufferedReader().useLines { AirportIndex.parseTsv(it) })
    }

    @Test fun loadsFullDataset() {
        assertTrue(index.size > 3500)
    }

    @Test fun regionalAustralianAirportsHaveLocalZones() {
        assertEquals(ZoneId.of("Australia/Melbourne"), index["AVV"]!!.zone)
        assertEquals(ZoneId.of("Australia/Broken_Hill"), index["BHQ"]!!.zone)
        assertEquals("AU", index["BNK"]!!.countryCode)
    }

    @Test fun searchPrefersBigAirportsWithinATier() {
        val codes = index.search("mel").map { it.iata }
        assertEquals("MEL", codes.first())
        assertTrue(codes.indexOf("AVV") in 0 until codes.indexOf("MLB"))
    }

    @Test fun lookupIsCaseInsensitive() {
        assertEquals("SYD", index["syd"]!!.iata)
    }
}
