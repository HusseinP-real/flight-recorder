package app.flyrecorder.data.importer

import app.flyrecorder.data.Airports
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId

class FlightyImportTest {
    private val header = "Date,Airline,Flight,From,To,Dep Terminal,Dep Gate,Arr Terminal,Arr Gate,Canceled,Diverted To," +
        "Gate Departure (Scheduled),Gate Departure (Actual),Take off (Scheduled),Take off (Actual)," +
        "Landing (Scheduled),Landing (Actual),Gate Arrival (Scheduled),Gate Arrival (Actual)," +
        "Aircraft Type Name,Tail Number,PNR,Seat,Seat Type,Cabin Class,Flight Reason,Notes," +
        "Flight Flighty ID,Airline Flighty ID,Departure Airport Flighty ID,Arrival Airport Flighty ID," +
        "Diverted To Airport Flighty ID,Aircraft Type Flighty ID"
    private val now = Instant.parse("2026-12-05T00:00:00Z")

    private fun row(vararg cells: Pair<String, String>): String {
        val map = cells.toMap()
        return header.split(',').joinToString(",") { map[it] ?: "" }
    }

    private fun parse(vararg rows: String) = FlightyImport.parse((listOf(header) + rows).joinToString("\r\n"), now) { Airports[it] }

    @Test fun readsLocalTimesInEachAirportZone() {
        val r = parse(row(
            "Airline" to "QFA", "Flight" to "401", "From" to "SYD", "To" to "MEL",
            "Take off (Scheduled)" to "2025-03-14T06:00", "Landing (Scheduled)" to "2025-03-14T07:35",
            "Take off (Actual)" to "2025-03-14T06:12", "Tail Number" to "vh-vza", "Cabin Class" to "ECONOMY",
            "Flight Reason" to "LEISURE", "Seat" to "14a", "Dep Terminal" to "3", "PNR" to " xyz 789",
        ))
        assertTrue(r.skipped.isEmpty())
        val f = r.flights.single()
        assertEquals("QF", f.airlineIata)
        assertEquals("401", f.flightNumber)
        assertEquals(ZonedDateTime.of(2025, 3, 14, 6, 0, 0, 0, ZoneId.of("Australia/Sydney")).toInstant(), f.departureScheduled)
        assertEquals(ZonedDateTime.of(2025, 3, 14, 6, 12, 0, 0, ZoneId.of("Australia/Sydney")).toInstant(), f.departureActual)
        assertEquals("VH-VZA", f.registration)
        assertEquals("14A", f.seat)
        assertEquals("XYZ789", f.bookingRef)
        assertEquals("3", f.departureTerminal)
        assertEquals(Cabin.Economy, f.cabin)
        assertEquals(TripPurpose.Leisure, f.purpose)
        assertEquals(FlightStatus.Landed, f.status)
        assertTrue(f.distanceKm in 690..720)
    }

    @Test fun usesGateTimesWhenRunwayTimesAreEmpty() {
        // Shape of a real export: only the gate columns are filled in.
        val r = parse(row(
            "Airline" to "JST", "Flight" to "823", "From" to "BNE", "To" to "SYD",
            "Gate Departure (Scheduled)" to "2025-07-26T17:40", "Gate Departure (Actual)" to "2025-07-26T18:03",
            "Gate Arrival (Scheduled)" to "2025-07-26T19:20", "Gate Arrival (Actual)" to "2025-07-26T19:26:40",
        ))
        assertTrue(r.skipped.isEmpty())
        val f = r.flights.single()
        assertEquals("JQ", f.airlineIata)
        assertEquals(ZonedDateTime.of(2025, 7, 26, 17, 40, 0, 0, ZoneId.of("Australia/Brisbane")).toInstant(), f.departureScheduled)
        assertEquals(ZonedDateTime.of(2025, 7, 26, 18, 3, 0, 0, ZoneId.of("Australia/Brisbane")).toInstant(), f.departureActual)
        assertEquals(ZonedDateTime.of(2025, 7, 26, 19, 26, 40, 0, ZoneId.of("Australia/Sydney")).toInstant(), f.arrivalActual)
        assertEquals(FlightStatus.Landed, f.status)
    }

    @Test fun crossDateLineUsesDestinationZone() {
        val f = parse(row(
            "Airline" to "NZ", "Flight" to "NZ6", "From" to "AKL", "To" to "LAX",
            "Take off (Scheduled)" to "2026-02-01T19:30", "Landing (Scheduled)" to "2026-02-01T10:45",
        )).flights.single()
        assertEquals("6", f.flightNumber)
        assertNull(f.bookingRef)
        assertEquals(12 * 60 + 15L, java.time.Duration.between(f.departureScheduled, f.arrivalScheduled).toMinutes())
    }

    @Test fun skipsUnknownAirportsAndMissingTimes() {
        val r = parse(
            row("Airline" to "QF", "Flight" to "1", "From" to "SYD", "To" to "ZZZ", "Take off (Scheduled)" to "2025-01-01T10:00", "Landing (Scheduled)" to "2025-01-01T12:00"),
            row("Airline" to "QF", "Flight" to "2", "From" to "SYD", "To" to "MEL"),
        )
        assertEquals(0, r.flights.size)
        assertEquals(listOf(FlightyImport.SkipReason.UnknownAirport, FlightyImport.SkipReason.MissingTime), r.skipped.map { it.reason })
        assertEquals(2, r.skipped.first().line)
    }

    @Test fun cancelledAndFutureStatus() {
        val r = parse(
            row("Airline" to "VA", "Flight" to "327", "From" to "MEL", "To" to "BNE", "Canceled" to "true",
                "Take off (Scheduled)" to "2025-06-01T18:00", "Landing (Scheduled)" to "2025-06-01T20:20"),
            row("Airline" to "VA", "Flight" to "328", "From" to "BNE", "To" to "MEL",
                "Take off (Scheduled)" to "2027-06-01T18:00", "Landing (Scheduled)" to "2027-06-01T20:20"),
        )
        assertEquals(listOf(FlightStatus.Cancelled, FlightStatus.Scheduled), r.flights.map { it.status })
    }

    @Test fun notesWithCommasAndNewlinesSurvive() {
        val r = parse(row("Airline" to "JQ", "Flight" to "501", "From" to "SYD", "To" to "OOL",
            "Take off (Scheduled)" to "2025-01-01T10:00", "Landing (Scheduled)" to "2025-01-01T11:20",
            "Notes" to "\"Window, great view\nof the coast \"\"wow\"\"\""))
        assertEquals("Window, great view\nof the coast \"wow\"", r.flights.single().notes)
    }

    @Test fun rejectsFilesThatAreNotFlightyExports() {
        val r = FlightyImport.parse("Date,From,To\n2025-01-01,SYD,MEL", now) { Airports[it] }
        assertTrue(r.missingColumns.containsAll(listOf("Airline", "Flight", "Take off (Scheduled)")))
    }

    @Test fun dropsDuplicatesAgainstLogbookAndWithinFile() {
        val one = row("Airline" to "QF", "Flight" to "401", "From" to "SYD", "To" to "MEL",
            "Take off (Scheduled)" to "2025-03-14T06:00", "Landing (Scheduled)" to "2025-03-14T07:35")
        val two = row("Airline" to "QF", "Flight" to "402", "From" to "MEL", "To" to "SYD",
            "Take off (Scheduled)" to "2025-03-15T06:00", "Landing (Scheduled)" to "2025-03-15T07:35")
        val first = parse(one).flights
        val (fresh, dupes) = FlightyImport.withoutDuplicates(parse(one, two, two).flights, existing = first)
        assertEquals(listOf("402"), fresh.map { it.flightNumber })
        assertEquals(2, dupes)
    }

    @Test fun airlineColumnFormats() {
        assertEquals("QF" to "401", FlightyImport.airlineAndNumber("QFA", "401"))
        assertEquals("QF" to "401", FlightyImport.airlineAndNumber("Qantas", "QF401"))
        assertEquals("CA" to "174", FlightyImport.airlineAndNumber("", "CA0174"))
        assertEquals("A6" to "7208", FlightyImport.airlineAndNumber("OTC", "7208"))
        assertNull(FlightyImport.airlineAndNumber("Some Unknown Air", "123"))
    }

    @Test fun csvHandlesBomAndQuotes() {
        assertEquals(listOf(listOf("a", "b,c"), listOf("1", "")), parseCsv("﻿a,\"b,c\"\r\n1,\r\n\r\n"))
    }
}
