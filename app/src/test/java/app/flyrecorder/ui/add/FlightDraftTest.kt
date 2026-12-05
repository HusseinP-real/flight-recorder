package app.flyrecorder.ui.add

import app.flyrecorder.data.Airports
import app.flyrecorder.model.FlightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class FlightDraftTest {
    private val now = Instant.parse("2026-12-05T00:00:00Z")
    private fun draft(from: String, to: String, date: String, dep: String, arr: String, code: String = "QF401") = FlightDraft(
        flightNumber = code,
        date = LocalDate.parse(date),
        from = Airports[from],
        to = Airports[to],
        departure = LocalTime.parse(dep),
        arrival = LocalTime.parse(arr),
    )

    @Test fun parsesFlightCodes() {
        assertEquals(FlightCode("QF", "401"), parseFlightCode("qf401"))
        assertEquals(FlightCode("QF", "1"), parseFlightCode("QF 001"))
        assertEquals(FlightCode("3K", "123"), parseFlightCode("3K123"))
        assertNull(parseFlightCode("12345"))
        assertNull(parseFlightCode("QANTAS"))
        assertNull(parseFlightCode(""))
    }

    @Test fun sameDayDomestic() {
        val s = draft("SYD", "MEL", "2026-12-18", "06:00", "07:35").schedule()!!
        assertEquals(95L, s.duration.toMinutes())
    }

    @Test fun overnightAcrossTimeZones() {
        // SYD 23:00 AEDT → PER 01:30 AWST next day: 5h30m.
        val s = draft("SYD", "PER", "2026-12-18", "23:00", "01:30").schedule()!!
        assertEquals(330L, s.duration.toMinutes())
    }

    @Test fun eastboundDateLineArrivesSameLocalDay() {
        // SYD 10:00 AEDT (UTC+11) → LAX 06:30 PST (UTC-8) the same calendar day: 15h30m.
        val s = draft("SYD", "LAX", "2026-12-18", "10:00", "06:30", "QF11").schedule()!!
        assertEquals(15L * 60 + 30, s.duration.toMinutes())
    }

    @Test fun westboundDateLineArrivesTwoDaysLater() {
        // LAX 22:30 → SYD 08:00, two calendar days later locally: about 14.5h.
        val s = draft("LAX", "SYD", "2026-12-18", "22:30", "08:00", "QF12").schedule()!!
        assertEquals(14L * 60 + 30, s.duration.toMinutes())
    }

    @Test fun validationFlagsMissingAndSameAirport() {
        val errors = FlightDraft(flightNumber = "x", from = Airports["SYD"], to = Airports["SYD"]).errors()
        assertTrue(DraftError.FlightNumber in errors)
        assertTrue(DraftError.SameAirport in errors)
        assertTrue(DraftError.Date in errors)
        assertTrue(FlightDraft().errors().containsAll(listOf(DraftError.From, DraftError.To, DraftError.Departure, DraftError.Arrival)))
    }

    @Test fun toEntityFillsDerivedFields() {
        val e = draft("SYD", "MEL", "2026-12-18", "06:00", "07:35").copy(seat = " 14a ").toEntity(now)!!
        assertEquals("QF", e.airlineIata)
        assertEquals("401", e.flightNumber)
        assertEquals("14A", e.seat)
        assertEquals(FlightStatus.Scheduled, e.status)
        assertTrue(e.distanceKm in 690..720)
        val past = draft("SYD", "MEL", "2026-01-10", "06:00", "07:35").toEntity(now)!!
        assertEquals(FlightStatus.Landed, past.status)
    }

    @Test fun airportSearchRanksCodeThenCity() {
        assertEquals("MEL", Airports.search("mel").first().iata)
        assertEquals("SYD", Airports.search("Syd").first().iata)
        assertTrue(Airports.search("tokyo").map { it.iata }.containsAll(listOf("HND", "NRT")))
        assertTrue(Airports.search("  ").isEmpty())
    }

    @Test fun parsesTimeDigits() {
        assertEquals(LocalTime.of(18, 35), parseTimeDigits("1835"))
        assertEquals(LocalTime.of(8, 5), parseTimeDigits("805"))
        assertEquals(LocalTime.of(6, 30), parseTimeDigits("630"))
        assertEquals(LocalTime.of(6, 30), parseTimeDigits("0630"))
        assertNull(parseTimeDigits("675"))
        assertNull(parseTimeDigits("2460"))
        assertNull(parseTimeDigits("18"))
        assertEquals("0605", LocalTime.of(6, 5).toDigits())
    }

    @Test fun suggestsPastRoutesByFlightCodePrefix() {
        val history = app.flyrecorder.data.SampleFlights.create(now)
        val qf = routeSuggestions("qf", history, { Airports[it] })
        assertTrue(qf.isNotEmpty())
        assertTrue(qf.all { it.code.airline == "QF" })
        assertEquals(qf.size, qf.distinctBy { Triple(it.code, it.from.iata, it.to.iata) }.size)

        val qf401 = routeSuggestions("QF 401", history, { Airports[it] }).first()
        assertEquals("SYD", qf401.from.iata)
        assertEquals("MEL", qf401.to.iata)
        assertEquals(LocalTime.of(6, 0), qf401.departure)
        assertEquals(LocalTime.of(7, 35), qf401.arrival)

        val filled = FlightDraft(date = LocalDate.parse("2026-12-14")).apply(qf401)
        assertTrue(filled.routeComplete())
        assertTrue(routeSuggestions("ZZ9", history, { Airports[it] }).isEmpty())
    }

    @Test fun editRoundTripKeepsHiddenFieldsAndDropsStaleActuals() {
        val stored = draft("SYD", "MEL", "2026-11-03", "06:00", "07:35").copy(seat = "12a").toEntity(now)!!.copy(
            id = 7, gate = "5", aircraft = "Boeing 737-800", bookingRef = "ABC123",
            departureActual = Instant.parse("2026-11-02T19:10:00Z"),
        )
        val draft = stored.toDraft { Airports[it] }
        assertEquals(LocalDate.parse("2026-11-03"), draft.date)
        assertEquals(LocalTime.parse("06:00"), draft.departure)
        assertEquals("12A", draft.seat)

        // Only the seat changed: everything else, including the actual time, stays.
        val sameTimes = draft.copy(seat = "14C").applyTo(stored, now)!!
        assertEquals(stored.copy(seat = "14C"), sameTimes)

        // New departure time: the old actual time no longer applies.
        val moved = draft.copy(departure = LocalTime.parse("07:00"), arrival = LocalTime.parse("08:35")).applyTo(stored, now)!!
        assertEquals(7L, moved.id)
        assertEquals("5", moved.gate)
        assertEquals("ABC123", moved.bookingRef)
        assertNull(moved.departureActual)
        assertEquals(Instant.parse("2026-11-02T20:00:00Z"), moved.departureScheduled)
    }

    @Test fun editKeepsCancelledStatus() {
        val stored = draft("SYD", "MEL", "2026-11-03", "06:00", "07:35").toEntity(now)!!.copy(status = FlightStatus.Cancelled)
        assertEquals(FlightStatus.Cancelled, stored.toDraft { Airports[it] }.applyTo(stored, now)!!.status)
    }

    @Test fun moreDetailsAreNormalisedOnSave() {
        val e = draft("SYD", "MEL", "2026-12-18", "06:00", "07:35").copy(
            departureTerminal = " t3 ", arrivalTerminal = "", gate = "12b",
            aircraft = "  Airbus   A330-300 ", registration = "vh-ebl", bookingRef = "ab c12 3",
        ).toEntity(now)!!
        assertEquals("T3", e.departureTerminal)
        assertNull(e.arrivalTerminal)
        assertEquals("12B", e.gate)
        assertEquals("Airbus A330-300", e.aircraft)
        assertEquals("VH-EBL", e.registration)
        assertEquals("ABC123", e.bookingRef)
    }

    @Test fun editWritesAndClearsMoreDetails() {
        val stored = draft("SYD", "MEL", "2026-11-03", "06:00", "07:35").toEntity(now)!!.copy(
            id = 3, gate = "5", registration = "VH-VXA", baggageBelt = "4",
        )
        val draft = stored.toDraft { Airports[it] }
        assertEquals("VH-VXA", draft.registration)
        assertTrue(draft.hasMoreDetails)

        val edited = draft.copy(gate = "", aircraft = "Boeing 737-800", departureTerminal = "3").applyTo(stored, now)!!
        assertNull(edited.gate)
        assertEquals("Boeing 737-800", edited.aircraft)
        assertEquals("3", edited.departureTerminal)
        assertEquals("VH-VXA", edited.registration)
        // Not on the form: kept.
        assertEquals("4", edited.baggageBelt)
        assertEquals(stored.createdAt, edited.createdAt)
    }

    @Test fun emptyDraftHasNoMoreDetails() {
        assertTrue(!FlightDraft().hasMoreDetails)
        assertTrue(!FlightDraft(gate = "  ").hasMoreDetails)
    }
}
