package app.flyrecorder.data.backup

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.enumOr
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Full logbook backup as JSON, and a spreadsheet-friendly CSV export.
 *
 * The JSON keeps every stored field (times as UTC instants, enums by name) so a restore puts the
 * logbook back exactly. Database ids are left out: restored flights get new ones.
 */
object Backup {
    const val FORMAT = "flyrecorder-backup"
    const val VERSION = 1

    @Serializable
    data class File(
        /** Required, so arbitrary JSON isn't mistaken for a backup. */
        val format: String,
        val version: Int = VERSION,
        val exportedAt: String,
        val flights: List<Flight>,
    )

    @Serializable
    data class Flight(
        val airline: String,
        val flightNumber: String,
        val from: String,
        val to: String,
        val departureScheduled: String,
        val arrivalScheduled: String,
        val departureActual: String? = null,
        val arrivalActual: String? = null,
        val departureTerminal: String? = null,
        val arrivalTerminal: String? = null,
        val gate: String? = null,
        val seat: String? = null,
        val aircraft: String? = null,
        val registration: String? = null,
        val distanceKm: Int,
        val status: String = FlightStatus.Scheduled.name,
        val notes: String? = null,
        val baggageBelt: String? = null,
        val cabin: String? = null,
        val purpose: String? = null,
        val bookingRef: String? = null,
        val createdAt: String? = null,
    )

    sealed interface ReadResult {
        data class Ok(val flights: List<FlightEntity>, val skipped: Int) : ReadResult
        /** Valid JSON (or not JSON at all) that isn't a flyRecorder backup. */
        data object NotABackup : ReadResult
        /** Written by a newer app version this one can't read. */
        data class TooNew(val version: Int) : ReadResult
    }

    private val json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun toJson(flights: List<FlightEntity>, now: Instant): String =
        json.encodeToString(File.serializer(), File(FORMAT, VERSION, now.toString(), flights = flights.map { it.toBackup() }))

    fun read(text: String, now: Instant): ReadResult {
        val file = runCatching { json.decodeFromString(File.serializer(), text.removePrefix("﻿")) }.getOrNull()
            ?: return ReadResult.NotABackup
        if (file.format != FORMAT) return ReadResult.NotABackup
        if (file.version > VERSION) return ReadResult.TooNew(file.version)
        val flights = file.flights.mapNotNull { it.toEntity(now) }
        return ReadResult.Ok(flights, file.flights.size - flights.size)
    }

    private fun FlightEntity.toBackup() = Flight(
        airline = airlineIata,
        flightNumber = flightNumber,
        from = fromIata,
        to = toIata,
        departureScheduled = departureScheduled.toString(),
        arrivalScheduled = arrivalScheduled.toString(),
        departureActual = departureActual?.toString(),
        arrivalActual = arrivalActual?.toString(),
        departureTerminal = departureTerminal,
        arrivalTerminal = arrivalTerminal,
        gate = gate,
        seat = seat,
        aircraft = aircraft,
        registration = registration,
        distanceKm = distanceKm,
        status = status.name,
        notes = notes,
        baggageBelt = baggageBelt,
        cabin = cabin?.name,
        purpose = purpose?.name,
        bookingRef = bookingRef,
        createdAt = createdAt.toString(),
    )

    /** Null when a required field is missing or unreadable; unknown enum names fall back leniently. */
    private fun Flight.toEntity(now: Instant): FlightEntity? {
        fun instant(s: String?) = s?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val dep = instant(departureScheduled) ?: return null
        val arr = instant(arrivalScheduled) ?: return null
        if (airline.isBlank() || flightNumber.isBlank() || from.isBlank() || to.isBlank()) return null
        return FlightEntity(
            airlineIata = airline.trim().uppercase(),
            flightNumber = flightNumber.trim().uppercase(),
            fromIata = from.trim().uppercase(),
            toIata = to.trim().uppercase(),
            departureScheduled = dep,
            arrivalScheduled = arr,
            departureActual = instant(departureActual),
            arrivalActual = instant(arrivalActual),
            departureTerminal = departureTerminal,
            arrivalTerminal = arrivalTerminal,
            gate = gate,
            seat = seat,
            aircraft = aircraft,
            registration = registration,
            distanceKm = distanceKm.coerceAtLeast(0),
            status = enumOr(status, FlightStatus.Scheduled),
            notes = notes,
            baggageBelt = baggageBelt,
            cabin = cabin?.let { enumValues<Cabin>().firstOrNull { c -> c.name == it } },
            purpose = purpose?.let { enumValues<TripPurpose>().firstOrNull { p -> p.name == it } },
            bookingRef = bookingRef,
            createdAt = instant(createdAt) ?: now,
        )
    }

    val csvHeader = listOf(
        "Date", "Flight", "Airline", "From", "To",
        "Departure (Scheduled)", "Departure (Actual)", "Arrival (Scheduled)", "Arrival (Actual)",
        "Dep Terminal", "Arr Terminal", "Gate", "Seat", "Cabin", "Aircraft", "Registration",
        "Distance (km)", "Status", "Purpose", "Booking Ref", "Baggage Belt", "Notes",
    )

    private val localTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /**
     * One row per flight, oldest first. Times are local at each airport (as on a boarding pass);
     * flights at an unknown airport fall back to UTC. Starts with a BOM so Excel reads UTF-8.
     */
    fun toCsv(flights: List<FlightEntity>, airports: (String) -> Airport?): String {
        val utc = ZoneId.of("UTC")
        fun zone(iata: String) = airports(iata)?.zone ?: utc
        val rows = flights.sortedBy { it.departureScheduled }.map { f ->
            val depZone = zone(f.fromIata)
            val arrZone = zone(f.toIata)
            fun Instant?.at(z: ZoneId) = this?.atZone(z)?.format(localTime).orEmpty()
            listOf(
                f.departureScheduled.atZone(depZone).toLocalDate().toString(),
                f.flightCode, f.airlineIata, f.fromIata, f.toIata,
                f.departureScheduled.at(depZone), f.departureActual.at(depZone),
                f.arrivalScheduled.at(arrZone), f.arrivalActual.at(arrZone),
                f.departureTerminal, f.arrivalTerminal, f.gate, f.seat, f.cabin?.name, f.aircraft, f.registration,
                f.distanceKm.toString(), f.status.name, f.purpose?.name, f.bookingRef, f.baggageBelt, f.notes,
            ).map { it.orEmpty() }
        }
        return "﻿" + (listOf(csvHeader) + rows).joinToString("\r\n", postfix = "\r\n") { row ->
            row.joinToString(",", transform = ::csvField)
        }
    }

    internal fun csvField(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\""
        else value
}
