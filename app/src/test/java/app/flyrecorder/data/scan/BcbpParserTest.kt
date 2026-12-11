package app.flyrecorder.data.scan

import app.flyrecorder.data.Airports
import app.flyrecorder.model.Cabin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BcbpParserTest {
    private fun legBlock(
        pnr: String,
        from: String,
        to: String,
        carrier: String,
        flight: String,
        julian: String,
        cabin: Char,
        seat: String,
        seq: String = "0012 ",
        status: Char = '1',
        varHex: String = "00",
        varData: String = "",
    ): String {
        return pnr.padEnd(7, ' ').take(7) +
            from.take(3) +
            to.take(3) +
            carrier.padEnd(3, ' ').take(3) +
            flight.padEnd(5, ' ').take(5) +
            julian.padStart(3, '0').take(3) +
            cabin +
            seat.padEnd(4, ' ').take(4) +
            seq.padEnd(5, ' ').take(5) +
            status +
            varHex.padStart(2, '0').take(2) +
            varData
    }

    @Test fun parsesSingleLegStandardBcbp() {
        val header = "M1SMITH/JOHN          E"
        val leg = legBlock(
            pnr = "K7QX2M",
            from = "SYD",
            to = "MEL",
            carrier = "QF",
            flight = "0401",
            julian = "352",
            cabin = 'Y',
            seat = "014A",
        )
        val legs = BcbpParser.parse(header + leg, LocalDate.of(2026, 12, 11))
        assertEquals(1, legs.size)
        val l = legs.single()
        assertEquals("QF", l.airlineIata)
        assertEquals("401", l.flightNumber)
        assertEquals("SYD", l.fromIata)
        assertEquals("MEL", l.toIata)
        assertEquals(LocalDate.of(2026, 12, 18), l.date)
        assertEquals(Cabin.Economy, l.cabin)
        assertEquals("14A", l.seat)
        assertEquals("K7QX2M", l.bookingRef)

        val draft = l.toDraft { Airports[it] }
        assertEquals("QF401", draft.flightNumber)
        assertEquals("SYD", draft.from?.iata)
        assertEquals("MEL", draft.to?.iata)
        assertEquals("14A", draft.seat)
        assertEquals("K7QX2M", draft.bookingRef)
        assertNull(draft.departure)
    }

    @Test fun parsesMultiLegWithConditionalDataAndIcaoCarrier() {
        val header = "M2PENG/HUSSEIN        E"
        val conditional = ">1180WW0000B1A" // 14 chars -> 0E hex
        val leg1 = legBlock(
            pnr = "ABC123",
            from = "MEL",
            to = "SIN",
            carrier = "QFA",
            flight = "0035",
            julian = "365",
            cabin = 'J',
            seat = "004K",
            varHex = "0E",
            varData = conditional,
        )
        val leg2 = legBlock(
            pnr = "ABC123",
            from = "SIN",
            to = "LHR",
            carrier = "QF",
            flight = "0001",
            julian = "001",
            cabin = 'F',
            seat = "001A",
        )
        val legs = BcbpParser.parse(header + leg1 + leg2, LocalDate.of(2026, 12, 28))
        assertEquals(2, legs.size)

        assertEquals("QF", legs[0].airlineIata)
        assertEquals("35", legs[0].flightNumber)
        assertEquals(LocalDate.of(2026, 12, 31), legs[0].date)
        assertEquals(Cabin.Business, legs[0].cabin)
        assertEquals("4K", legs[0].seat)

        assertEquals("QF", legs[1].airlineIata)
        assertEquals("1", legs[1].flightNumber)
        assertEquals(LocalDate.of(2027, 1, 1), legs[1].date)
        assertEquals(Cabin.First, legs[1].cabin)
        assertEquals("1A", legs[1].seat)
    }

    @Test fun resolvesYearBoundaryBackwardsWhenScanningJanuaryInDecember() {
        val header = "M1DOE/JANE            E"
        val leg = legBlock("PNR123", "SYD", "BNE", "VA", "0912", "360", 'W', "010C")
        val legs = BcbpParser.parse(header + leg, LocalDate.of(2027, 1, 3))
        assertEquals(1, legs.size)
        assertEquals(LocalDate.of(2026, 12, 26), legs[0].date)
        assertEquals(Cabin.PremiumEconomy, legs[0].cabin)
    }

    @Test fun ignoresNonSeatTokensAndRejectsInvalidInputs() {
        val header = "M1DOE/BABY            E"
        val inf = BcbpParser.parse(header + legBlock("PNR1", "SYD", "MEL", "JQ", "0500", "352", 'Y', "INF "), LocalDate.of(2026, 12, 11))
        assertEquals("", inf.single().seat)
        val gate = BcbpParser.parse(header + legBlock("PNR1", "SYD", "MEL", "JQ", "0500", "352", 'Y', "GATE"), LocalDate.of(2026, 12, 11))
        assertEquals("", gate.single().seat)
        val zeros = BcbpParser.parse(header + legBlock("PNR1", "SYD", "MEL", "JQ", "0500", "352", 'Y', "0000"), LocalDate.of(2026, 12, 11))
        assertEquals("", zeros.single().seat)

        assertTrue(BcbpParser.parse("https://example.com").isEmpty())
        assertTrue(BcbpParser.parse("M0TOO_SHORT").isEmpty())
        assertTrue(BcbpParser.parse("M1" + " ".repeat(58)).isEmpty())
    }
}
