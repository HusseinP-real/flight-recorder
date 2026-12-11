package app.flyrecorder.data.scan

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.lookup.LookupLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ScreenshotParserTest {
    private val refDate = LocalDate.of(2026, 12, 11)

    @Test fun mergesLatinAndChineseLinesByBoundingBox() {
        val latin = listOf(
            OcrLine("QF401 Thu 18 Dec", OcrBox(10, 100, 300, 130)),
            OcrLine("SYD 06:00 -> MEL 07:35", OcrBox(10, 140, 320, 170)),
            OcrLine("Seat 14A", OcrBox(250, 100, 340, 130)),
        )
        val chinese = listOf(
            OcrLine("出票成功", OcrBox(10, 20, 140, 50)),
            OcrLine("QF401 l2月18日", OcrBox(10, 102, 220, 128)),
            OcrLine("SYD 06:00 -> MEL 07:35", OcrBox(10, 142, 315, 168)),
        )
        val merged = ScreenshotParser.mergeOcrLines(latin, chinese)
        assertEquals(4, merged.size)
        assertEquals("出票成功", merged[0].text)
        // Mixed CJK + flight line uses Chinese recognizer; pure Latin line keeps Latin recognizer.
        assertEquals("QF401 l2月18日", merged[1].text)
        assertEquals("Seat 14A", merged[2].text)
        assertEquals("SYD 06:00 -> MEL 07:35", merged[3].text)
    }

    @Test fun parsesFigmaEnglishMultiSegmentWithCutOffTimeAndLoggedDuplicate() {
        val lines = listOf(
            OcrLine("Trip confirmed"),
            OcrLine("Booking ref K7QX2M"),
            OcrLine("QF401 Thu 18 Dec Seat 14A"),
            OcrLine("SYD 06:00 → MEL 07:35"),
            OcrLine("Boeing 737-800"),
            OcrLine("QF436 Sun 21 Dec Seat 22F"),
            OcrLine("MEL 18:00 → SYD 19:2"),
            OcrLine("VA812 Mon 1 Dec · Past trip"),
            OcrLine("SYD 07:00 → MEL 08:30"),
        )
        val existing = listOf(
            FlightEntity(
                airlineIata = "VA",
                flightNumber = "812",
                fromIata = "SYD",
                toIata = "MEL",
                departureScheduled = LocalDateTime.of(2026, 12, 1, 7, 0).atZone(ZoneId.of("Australia/Sydney")).toInstant(),
                arrivalScheduled = LocalDateTime.of(2026, 12, 1, 8, 30).atZone(ZoneId.of("Australia/Melbourne")).toInstant(),
                distanceKm = 706,
            ),
        )
        val cachedLookup: (String, LocalDate) -> List<LookupLeg> = { code, date ->
            if (code == "QF436") listOf(
                LookupLeg(
                    date = date,
                    from = "MEL",
                    to = "SYD",
                    departure = date.atTime(18, 0),
                    arrival = date.atTime(19, 25),
                    departureTerminal = "T1",
                    arrivalTerminal = "T3",
                ),
            ) else emptyList()
        }

        val result = ScreenshotParser.parse(
            lines = lines,
            referenceDate = refDate,
            airports = { Airports[it] },
            existingFlights = existing,
            cachedLookup = cachedLookup,
        )

        assertEquals(3, result.candidates.size)

        val qf401 = result.candidates[0]
        assertEquals("QF401", qf401.draft.flightNumber)
        assertEquals(LocalDate.of(2026, 12, 18), qf401.draft.date)
        assertEquals("SYD", qf401.draft.from?.iata)
        assertEquals("MEL", qf401.draft.to?.iata)
        assertEquals(LocalTime.of(6, 0), qf401.draft.departure)
        assertEquals(LocalTime.of(7, 35), qf401.draft.arrival)
        assertEquals("14A", qf401.draft.seat)
        assertEquals("K7QX2M", qf401.draft.bookingRef)
        assertEquals("Boeing 737-800", qf401.draft.aircraft)
        assertTrue(qf401.uncertain.isEmpty())
        assertFalse(qf401.alreadyLogged)

        val qf436 = result.candidates[1]
        assertEquals("QF436", qf436.draft.flightNumber)
        assertEquals(LocalDate.of(2026, 12, 21), qf436.draft.date)
        assertEquals(LocalTime.of(18, 0), qf436.draft.departure)
        assertEquals(LocalTime.of(19, 25), qf436.draft.arrival)
        assertEquals("T1", qf436.draft.departureTerminal)
        assertEquals("T3", qf436.draft.arrivalTerminal)
        assertEquals(setOf(UncertainField.ArrivalTime), qf436.uncertain)
        assertEquals(UncertaintyKind.ArrivalCutOffUsual, qf436.uncertaintyKind)
        assertFalse(qf436.alreadyLogged)

        val va812 = result.candidates[2]
        assertEquals("VA812", va812.draft.flightNumber)
        assertEquals(LocalDate.of(2026, 12, 1), va812.draft.date)
        assertTrue(va812.alreadyLogged)
    }

    @Test fun parsesChineseBookingConfirmationWithCityNames() {
        val lines = listOf(
            OcrLine("出票成功"),
            OcrLine("订单号 K7QX2M"),
            OcrLine("MU561 12月18日 周四 座位 14A"),
            OcrLine("上海浦东 T2 08:30 → 悉尼 T1 22:15"),
            OcrLine("波音 777-300ER"),
        )
        val result = ScreenshotParser.parse(
            lines = lines,
            referenceDate = refDate,
            airports = { Airports[it] },
        )
        assertTrue(result.hasCjk)
        assertEquals(1, result.candidates.size)
        val c = result.candidates.single()
        assertEquals("MU561", c.draft.flightNumber)
        assertEquals(LocalDate.of(2026, 12, 18), c.draft.date)
        assertEquals("PVG", c.draft.from?.iata)
        assertEquals("SYD", c.draft.to?.iata)
        assertEquals("T2", c.draft.departureTerminal)
        assertEquals("T1", c.draft.arrivalTerminal)
        assertEquals(LocalTime.of(8, 30), c.draft.departure)
        assertEquals(LocalTime.of(22, 15), c.draft.arrival)
        assertEquals("14A", c.draft.seat)
        assertEquals("K7QX2M", c.draft.bookingRef)
        assertTrue(c.uncertain.isEmpty())
    }

    @Test fun deduplicatesRepeatedFlightNumbersAndIgnoresAircraftOrStopwords() {
        val lines = listOf(
            OcrLine("MON 18 DEC · REF ABC123 · AUD 499"),
            OcrLine("QF401 SYD → MEL"),
            OcrLine("06:00 - 07:35 · Boeing 737-800 · Airbus A320"),
            OcrLine("QF401 18 Dec SYD -> MEL"),
            OcrLine("Seat 12F"),
        )
        val result = ScreenshotParser.parse(
            lines = lines,
            referenceDate = refDate,
            airports = { Airports[it] },
        )
        assertEquals(1, result.candidates.size)
        val c = result.candidates.single()
        assertEquals("QF401", c.draft.flightNumber)
        assertEquals("12F", c.draft.seat)
        assertEquals(LocalTime.of(6, 0), c.draft.departure)
        assertEquals(LocalTime.of(7, 35), c.draft.arrival)
    }

    @Test fun enrichesBcbpMissingTimesFromHistory() {
        val bcbp = BcbpParser.parse(
            "M1SMITH/JOHN          EK7QX2M SYDMELQF 0401 352Y014A0012 100",
            refDate,
        ).single()
        val history = listOf(
            FlightEntity(
                airlineIata = "QF",
                flightNumber = "401",
                fromIata = "SYD",
                toIata = "MEL",
                departureScheduled = LocalDateTime.of(2026, 11, 10, 6, 0).atZone(ZoneId.of("Australia/Sydney")).toInstant(),
                arrivalScheduled = LocalDateTime.of(2026, 11, 10, 7, 35).atZone(ZoneId.of("Australia/Melbourne")).toInstant(),
                distanceKm = 706,
            ),
        )
        val enriched = ScreenshotParser.enrichCandidate(
            id = "bcbp-0",
            draft = bcbp.toDraft { Airports[it] },
            airports = { Airports[it] },
            existingFlights = history,
        )
        assertEquals(LocalTime.of(6, 0), enriched.draft.departure)
        assertEquals(LocalTime.of(7, 35), enriched.draft.arrival)
        assertEquals(setOf(UncertainField.DepartureTime, UncertainField.ArrivalTime), enriched.uncertain)
        assertEquals(UncertaintyKind.ArrivalMissingUsual, enriched.uncertaintyKind)
    }

    @Test fun extractsFoundBitsAndFallbackDraftWhenNoFlightNumberFound() {
        val lines = listOf(
            OcrLine("Thu 18 Dec"),
            OcrLine("Sydney · SYD"),
            OcrLine("Seat 14A"),
            OcrLine("Booking ref K7QX2M"),
        )
        val result = ScreenshotParser.parse(
            lines = lines,
            referenceDate = refDate,
            airports = { Airports[it] },
        )
        assertTrue(result.candidates.isEmpty())
        assertEquals(0, result.flightNumberCount)
        assertEquals(4, result.foundBits.size)
        assertEquals(LocalDate.of(2026, 12, 18), result.fallbackDraft.date)
        assertEquals("SYD", result.fallbackDraft.from?.iata)
        assertNull(result.fallbackDraft.to)
        assertEquals("14A", result.fallbackDraft.seat)
        assertEquals("K7QX2M", result.fallbackDraft.bookingRef)
    }
}
