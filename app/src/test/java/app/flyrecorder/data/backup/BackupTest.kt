package app.flyrecorder.data.backup

import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.importer.FlightyImport
import app.flyrecorder.data.importer.parseCsv
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BackupTest {
    private val now = Instant.parse("2026-12-05T00:00:00Z")

    private val full = FlightEntity(
        id = 42,
        airlineIata = "QF", flightNumber = "401", fromIata = "SYD", toIata = "MEL",
        departureScheduled = Instant.parse("2025-03-13T19:00:00Z"),
        arrivalScheduled = Instant.parse("2025-03-13T20:35:00Z"),
        departureActual = Instant.parse("2025-03-13T19:12:00Z"),
        arrivalActual = Instant.parse("2025-03-13T20:41:00Z"),
        departureTerminal = "3", arrivalTerminal = "1", gate = "12B", seat = "14A",
        aircraft = "Boeing 737-800", registration = "VH-VZA", distanceKm = 705,
        status = FlightStatus.Landed, notes = "Window, \"great\" view,\nsunrise",
        baggageBelt = "5", cabin = Cabin.Business, purpose = TripPurpose.Leisure, bookingRef = "XYZ789",
        createdAt = Instant.parse("2025-01-01T00:00:00Z"),
    )
    private val bare = FlightEntity(
        airlineIata = "VA", flightNumber = "800", fromIata = "MEL", toIata = "SYD",
        departureScheduled = Instant.parse("2026-12-20T00:00:00Z"),
        arrivalScheduled = Instant.parse("2026-12-20T01:30:00Z"),
        distanceKm = 705, createdAt = Instant.parse("2026-11-01T00:00:00Z"),
    )

    private fun ok(r: Backup.ReadResult) = r as Backup.ReadResult.Ok

    @Test fun roundTripKeepsEveryFieldButId() {
        val r = ok(Backup.read(Backup.toJson(listOf(full, bare), now), now))
        assertEquals(0, r.skipped)
        assertEquals(listOf(full.copy(id = 0), bare), r.flights)
    }

    @Test fun restoringIntoSameLogbookAddsNothing() {
        val restored = ok(Backup.read(Backup.toJson(listOf(full, bare), now), now)).flights
        val (fresh, dupes) = FlightyImport.withoutDuplicates(restored, listOf(full, bare))
        assertTrue(fresh.isEmpty())
        assertEquals(2, dupes)
    }

    @Test fun fileNamesItsFormatAndVersion() {
        val text = Backup.toJson(listOf(bare), now)
        assertTrue(text.contains("\"format\": \"flyrecorder-backup\""))
        assertTrue(text.contains("\"version\": 1"))
        assertTrue(text.contains("\"status\": \"Scheduled\""))
    }

    @Test fun rejectsOtherFilesAndNewerVersions() {
        assertEquals(Backup.ReadResult.NotABackup, Backup.read("""{"exportedAt":"x","flights":[]}""", now))
        assertEquals(Backup.ReadResult.NotABackup, Backup.read("Date,Airline,Flight", now))
        assertEquals(Backup.ReadResult.NotABackup, Backup.read("""{"format":"other","exportedAt":"x","flights":[]}""", now))
        assertEquals(Backup.ReadResult.TooNew(2), Backup.read("""{"format":"flyrecorder-backup","version":2,"exportedAt":"x","flights":[]}""", now))
    }

    @Test fun readsLenientlyAndSkipsBrokenFlights() {
        val text = """
            {"format":"flyrecorder-backup","version":1,"exportedAt":"2026-01-01T00:00:00Z","futureField":true,"flights":[
              {"airline":"qf","flightNumber":"1","from":"syd","to":"lhr","departureScheduled":"2025-05-01T06:00:00Z",
               "arrivalScheduled":"2025-05-02T06:00:00Z","distanceKm":17016,"status":"Teleported","cabin":"Suite"},
              {"airline":"QF","flightNumber":"2","from":"LHR","to":"SYD","departureScheduled":"not a time",
               "arrivalScheduled":"2025-05-02T06:00:00Z","distanceKm":17016}
            ]}
        """.trimIndent()
        val r = ok(Backup.read(text, now))
        assertEquals(1, r.skipped)
        val f = r.flights.single()
        assertEquals("QF", f.airlineIata)
        assertEquals("SYD", f.fromIata)
        assertEquals(FlightStatus.Scheduled, f.status)
        assertEquals(null, f.cabin)
        assertEquals(now, f.createdAt)
    }

    @Test fun csvUsesLocalTimesAndQuotesSafely() {
        val csv = Backup.toCsv(listOf(bare, full)) { Airports[it] }
        assertTrue(csv.startsWith("﻿"))
        val rows = parseCsv(csv)
        assertEquals(Backup.csvHeader, rows[0])
        assertEquals(3, rows.size)
        val row = Backup.csvHeader.zip(rows[1]).toMap()
        // Sorted oldest first; Sydney is UTC+11 in March (AEDT).
        assertEquals("QF401", row["Flight"])
        assertEquals("2025-03-14", row["Date"])
        assertEquals("2025-03-14 06:00", row["Departure (Scheduled)"])
        assertEquals("2025-03-14 07:41", row["Arrival (Actual)"])
        assertEquals("Window, \"great\" view,\nsunrise", row["Notes"])
        assertEquals("Business", row["Cabin"])
        assertEquals("", Backup.csvHeader.zip(rows[2]).toMap()["Seat"])
    }
}
