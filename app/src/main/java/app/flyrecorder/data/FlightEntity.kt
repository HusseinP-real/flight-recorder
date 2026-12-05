package app.flyrecorder.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import java.time.Instant

/**
 * One flight leg. Times are absolute instants; they are shown in each airport's own time zone.
 */
@Entity(tableName = "flights", indices = [Index("departureScheduled")])
data class FlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val airlineIata: String,
    /** Flight number without the airline prefix, e.g. "401" for QF401. */
    val flightNumber: String,
    val fromIata: String,
    val toIata: String,
    val departureScheduled: Instant,
    val arrivalScheduled: Instant,
    val departureActual: Instant? = null,
    val arrivalActual: Instant? = null,
    val departureTerminal: String? = null,
    val arrivalTerminal: String? = null,
    val gate: String? = null,
    val seat: String? = null,
    val aircraft: String? = null,
    val registration: String? = null,
    val distanceKm: Int,
    val status: FlightStatus = FlightStatus.Scheduled,
    val notes: String? = null,
    // v2
    val baggageBelt: String? = null,
    val cabin: Cabin? = null,
    val purpose: TripPurpose? = null,
    val bookingRef: String? = null,
    val createdAt: Instant = Instant.now(),
) {
    val flightCode: String get() = airlineIata + flightNumber
}
