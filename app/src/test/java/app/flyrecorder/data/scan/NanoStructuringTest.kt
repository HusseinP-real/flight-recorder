package app.flyrecorder.data.scan

import app.flyrecorder.data.Airports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NanoStructuringTest {
    private val refDate = LocalDate.of(2026, 12, 11)
    private val airports: (String) -> app.flyrecorder.data.Airport? = { Airports[it] }

    private fun parse(answer: String, text: String) =
        NanoResultValidator.parse(answer, text, refDate, airports)

    // region validator

    @Test fun discardsAnswersThatAreNotTheAskedJson() {
        val text = "QF401 18 Dec SYD 06:00 MEL 07:35"
        assertNull(parse("Sure! Here are your flights: QF401", text))
        assertNull(parse("{\"legs\":[]}", text))
        assertNull(parse("{\"flights\":\"QF401\"}", text))
        assertNull(parse("{\"flights\":[\"QF401\"]}", text))
        assertNull(parse("{\"flights\":[{\"flightNumber\":\"QF401\",}]", text))
    }

    @Test fun readsJsonInsideCodeFences() {
        val answer = """```json
            {"flights":[{"flightNumber":"QF401","date":"2026-12-18","from":"SYD","to":"MEL","departTime":"06:00","arriveTime":"07:35","seat":"14A","bookingRef":"K7QX2M"}]}
            ```"""
        val text = "Booking ref K7QX2M\nQF401 Thu 18 Dec Seat 14A\nSYD 06:00 → MEL 07:35"
        val f = parse(answer, text)!!.single()
        assertEquals("QF401", f.code)
        assertEquals(LocalDate.of(2026, 12, 18), f.date)
        assertEquals("SYD", f.from?.iata)
        assertEquals("MEL", f.to?.iata)
        assertEquals(LocalTime.of(6, 0), f.departure)
        assertEquals(LocalTime.of(7, 35), f.arrival)
        assertEquals("14A", f.seat)
        assertEquals("K7QX2M", f.bookingRef)
    }

    @Test fun dropsFlightsWhoseNumberIsNotInTheText() {
        val answer = """{"flights":[{"flightNumber":"QF401"},{"flightNumber":"QF4011"},{"flightNumber":"VA812"}]}"""
        val flights = parse(answer, "QF 0401 to Melbourne")!!
        assertEquals(listOf("QF401"), flights.map { it.code })
    }

    @Test fun dropsFieldsTheTextDoesNotBackUp() {
        val answer = """{"flights":[{"flightNumber":"MU5101","date":"2026-12-20","from":"PVG","to":"PEK","departTime":"09:00","arriveTime":"11:20","seat":"31C","bookingRef":"ABC123"}]}"""
        val text = "东方航空 MU5101 12月18日 上海浦东 08:00 → 北京首都 11:20"
        val f = parse(answer, text)!!.single()
        assertNull("day 20 isn't in the text", f.date)
        assertNull("09:00 isn't in the text", f.departure)
        assertEquals(LocalTime.of(11, 20), f.arrival)
        assertNull(f.seat)
        assertNull(f.bookingRef)
        // Airports come from the table, not the text: Chinese city names map to codes.
        assertEquals("PVG", f.from?.iata)
        assertEquals("PEK", f.to?.iata)
    }

    @Test fun dropsUnknownAirportsAndSameAirportRoutes() {
        val text = "QF401 SYD MEL"
        assertNull(parse("""{"flights":[{"flightNumber":"QF401","from":"XQZ","to":"MEL"}]}""", text)!!.single().from)
        val same = parse("""{"flights":[{"flightNumber":"QF401","from":"SYD","to":"SYD"}]}""", text)!!.single()
        assertNull(same.from)
        assertNull(same.to)
    }

    @Test fun ignoresNullsAndWrongTypes() {
        val f = parse(
            """{"flights":[{"flightNumber":"QF401","date":null,"from":12,"to":"mel","departTime":"6am","extra":"x"}]}""",
            "QF401 MEL",
        )!!.single()
        assertNull(f.date)
        assertNull(f.from)
        assertEquals("MEL", f.to?.iata)
        assertNull(f.departure)
    }

    @Test fun checksDatesInManyWrittenForms() {
        val d = "2026-12-18"
        assertNotNull(NanoResultValidator.checkDate(d, "Thu 18 Dec", refDate))
        assertNotNull(NanoResultValidator.checkDate(d, "12月18日", refDate))
        assertNotNull(NanoResultValidator.checkDate(d, "18/12/2026", refDate))
        assertNotNull(NanoResultValidator.checkDate(d, "2026-12-18", refDate))
        assertNull(NanoResultValidator.checkDate(d, "Thu 18 Nov", refDate))
        assertNull(NanoResultValidator.checkDate(d, "Dec 8", refDate))
        assertNull(NanoResultValidator.checkDate("2031-12-18", "18 Dec", refDate))
        assertNull(NanoResultValidator.checkDate("18/12/2026", "18 Dec", refDate))
    }

    @Test fun checksTimesInManyWrittenForms() {
        assertEquals(LocalTime.of(6, 0), NanoResultValidator.checkTime("06:00", "dep 6:00"))
        assertEquals(LocalTime.of(6, 0), NanoResultValidator.checkTime("06:00", "dep 0600"))
        assertEquals(LocalTime.of(18, 5), NanoResultValidator.checkTime("18:05", "dep 6:05 PM"))
        assertEquals(LocalTime.of(18, 5), NanoResultValidator.checkTime("18:05", "起飞 18：05"))
        assertNull(NanoResultValidator.checkTime("06:00", "dep 16:00"))
        assertNull(NanoResultValidator.checkTime("25:00", "25:00"))
    }

    // endregion

    // region merge

    private fun rulesFor(vararg lines: String) = ScreenshotParser.parse(
        lines = lines.map { OcrLine(it) },
        referenceDate = refDate,
        airports = airports,
    )

    @Test fun modelFillsMissingRouteButNeverReplacesRuleValues() {
        val rules = rulesFor("QF401 Thu 18 Dec", "06:00 → 07:35")
        val before = rules.candidates.single()
        assertNull(before.draft.from)

        val nano = NanoFlight(
            airline = "QF", number = "401",
            date = LocalDate.of(2026, 12, 19), // disagrees with the rules: ignored
            from = Airports["SYD"], to = Airports["MEL"],
            departure = LocalTime.of(6, 0),
        )
        val merged = NanoMerge.merge(rules, listOf(nano), refDate, airports).candidates.single()
        assertEquals(LocalDate.of(2026, 12, 18), merged.draft.date)
        assertEquals("SYD", merged.draft.from?.iata)
        assertEquals("MEL", merged.draft.to?.iata)
        assertEquals(UncertaintyKind.ReadByModelCheck, merged.uncertaintyKind)
        assertTrue(UncertainField.Route in merged.uncertain)
    }

    @Test fun modelReplacesOnlyGuessedTimes() {
        val rules = rulesFor("QF401 18 Dec SYD 06:00 → MEL 07:3")
        val c = rules.candidates.single()
        assertEquals(LocalTime.of(6, 0), c.draft.departure)
        assertTrue(UncertainField.ArrivalTime in c.uncertain)

        val nano = NanoFlight("QF", "401", departure = LocalTime.of(6, 5), arrival = LocalTime.of(7, 35))
        val merged = NanoMerge.merge(rules, listOf(nano), refDate, airports).candidates.single()
        assertEquals(LocalTime.of(6, 0), merged.draft.departure)
        assertEquals(LocalTime.of(7, 35), merged.draft.arrival)
        assertTrue(UncertainField.ArrivalTime in merged.uncertain)
    }

    @Test fun flightsOnlyTheModelFoundBecomeUncertainCandidates() {
        val rules = rulesFor("出票成功", "国航 CA 1501", "北京首都 → 上海虹桥")
        val nano = listOf(
            NanoFlight("CA", "1501", from = Airports["PEK"], to = Airports["SHA"], date = LocalDate.of(2026, 12, 20)),
        )
        val merged = NanoMerge.merge(rules, nano, refDate, airports)
        val c = merged.candidates.single()
        assertEquals("PEK", c.draft.from?.iata)
        assertTrue(UncertainField.Route in c.uncertain)
        assertTrue(UncertainField.Date in c.uncertain)
        assertFalse(c.alreadyLogged)
    }

    @Test fun modelTurnsANoFlightResultIntoCandidates() {
        val rules = rulesFor("Your trip to Melbourne", "18 Dec")
        assertTrue(rules.candidates.isEmpty())
        // The rules can't see "J Q 501" as a flight number; the model can (and the validator checks the text).
        val nano = NanoResultValidator.parse(
            """{"flights":[{"flightNumber":"JQ501","to":"MEL"}]}""",
            "Your trip to Melbourne JQ 501 18 Dec", refDate, airports,
        )!!
        val merged = NanoMerge.merge(rules, nano, refDate, airports)
        assertEquals("JQ501", merged.candidates.single().draft.flightNumber)
        assertTrue(merged.foundBits.isEmpty())
    }

    @Test fun noModelFlightsLeavesTheResultAlone() {
        val rules = rulesFor("QF401 18 Dec SYD 06:00 → MEL 07:35")
        assertEquals(rules, NanoMerge.merge(rules, emptyList(), refDate, airports))
    }

    @Test fun promptTrimsLongText() {
        val text = NanoPrompt.userText("x".repeat(10_000), refDate)
        assertTrue(text.length < NanoPrompt.MAX_TEXT_CHARS + 40)
        assertTrue(text.startsWith("Today is 2026-12-11."))
    }

    // endregion
}
