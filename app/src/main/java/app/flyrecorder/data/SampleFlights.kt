package app.flyrecorder.data

import app.flyrecorder.data.importer.FlightyImport
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.model.TripPurpose
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Sample logbook: two upcoming trips (relative to now) and history in 2025–2026. Seeded into an
 * empty logbook in debug builds, and loadable from Settings in any build for testers.
 */
object SampleFlights {
    private class Leg(
        val code: String, val from: String, val to: String,
        val date: LocalDate, val time: String, val minutes: Long,
        val aircraft: String, val seat: String? = null,
        val depT: String? = null, val arrT: String? = null, val gate: String? = null,
        val status: FlightStatus = FlightStatus.Landed,
        val rego: String? = null,
        val cabin: Cabin = Cabin.Economy,
        val purpose: TripPurpose = TripPurpose.Leisure,
        val booking: String? = null,
    )

    private fun build(leg: Leg): FlightEntity {
        val from = requireNotNull(Airports[leg.from]) { leg.from }
        val to = requireNotNull(Airports[leg.to]) { leg.to }
        val dep = LocalDateTime.of(leg.date, LocalTime.parse(leg.time)).atZone(from.zone).toInstant()
        return FlightEntity(
            airlineIata = leg.code.take(2),
            flightNumber = leg.code.drop(2),
            fromIata = from.iata,
            toIata = to.iata,
            departureScheduled = dep,
            arrivalScheduled = dep.plusSeconds(leg.minutes * 60),
            departureTerminal = leg.depT,
            arrivalTerminal = leg.arrT,
            gate = leg.gate,
            seat = leg.seat,
            aircraft = leg.aircraft,
            distanceKm = greatCircleKm(from, to),
            status = leg.status,
            registration = leg.rego,
            cabin = leg.cabin,
            purpose = leg.purpose,
            bookingRef = leg.booking,
        )
    }

    fun create(now: Instant = Instant.now()): List<FlightEntity> {
        val today = now.atZone(ZoneId.of("Australia/Sydney")).toLocalDate()
        fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
        val legs = listOf(
            // Upcoming
            Leg("QF401", "SYD", "MEL", today.plusDays(13), "06:00", 95, "Boeing 737-800", "14A", "T3", "T1", "5", FlightStatus.OnTime, rego = "VH-VZA", booking = "QX7K2M"),
            Leg("VA327", "MEL", "BNE", today.plusDays(17), "18:00", 135, "Boeing 737-800", "9F", "T3", "D", status = FlightStatus.Scheduled, rego = "VH-YIR", purpose = TripPurpose.Business, booking = "VB4N9P"),
            // 2026
            Leg("QF575", "SYD", "PER", d(2026, 12, 3), "08:50", 315, "A330-200", "3A", "T3", "T4"),
            Leg("JQ771", "ADL", "SYD", d(2026, 11, 21), "13:25", 125, "A320", "12C", arrT = "T2"),
            Leg("QF737", "SYD", "ADL", d(2026, 11, 8), "09:15", 125, "737-800", "18F", "T3", "T1", rego = "VH-VZA"),
            Leg("VA841", "MEL", "SYD", d(2026, 10, 19), "17:00", 90, "737-800", "6A", "T3", "T2"),
            Leg("QF409", "SYD", "MEL", d(2026, 10, 15), "07:00", 95, "737-800", "22A", "T3", "T1", rego = "VH-VZA", purpose = TripPurpose.Business),
            Leg("SQ231", "SIN", "SYD", d(2026, 9, 2), "20:55", 465, "A380-800", "61A", "T3", "T1", rego = "9V-SKS", cabin = Cabin.PremiumEconomy),
            Leg("SQ222", "SYD", "SIN", d(2026, 8, 24), "16:05", 485, "A350-900", "45K", "T1", "T3"),
            Leg("VA930", "BNE", "SYD", d(2026, 7, 12), "15:30", 95, "737-8", "4F", "D", "T2"),
            Leg("QF520", "SYD", "BNE", d(2026, 7, 9), "10:00", 90, "737-800", "11A", "T3", "D"),
            Leg("QF26", "HND", "SYD", d(2026, 5, 18), "20:55", 585, "A330-300", "40K", "T3", "T1"),
            Leg("QF25", "SYD", "HND", d(2026, 5, 5), "09:00", 600, "A330-300", "42A", "T1", "T3"),
            Leg("QF1474", "CBR", "SYD", d(2026, 3, 14), "17:30", 55, "Dash 8-400", "5D"),
            Leg("QF1473", "SYD", "CBR", d(2026, 3, 12), "07:30", 55, "Dash 8-400", "3A", "T2"),
            Leg("JQ712", "HBA", "MEL", d(2026, 1, 20), "12:00", 75, "A320", "20F", arrT = "T4"),
            Leg("JQ711", "MEL", "HBA", d(2026, 1, 16), "09:00", 75, "A320", "15A", "T4"),
            // 2025
            Leg("NZ103", "AKL", "SYD", d(2025, 12, 22), "07:00", 205, "A321neo", "7A", "I", "T1"),
            Leg("NZ104", "SYD", "AKL", d(2025, 12, 18), "11:00", 185, "A321neo", "8F", "T1", "I"),
            Leg("QF576", "PER", "SYD", d(2025, 9, 30), "12:00", 260, "A330-200", "5K", "T4", "T3"),
            Leg("QF575", "SYD", "PER", d(2025, 9, 26), "08:50", 315, "A330-200", "4A", "T3", "T4"),
            Leg("VA524", "OOL", "SYD", d(2025, 6, 10), "14:40", 85, "737-800", "10A", arrT = "T2"),
            Leg("VA519", "SYD", "OOL", d(2025, 6, 6), "09:30", 85, "737-800", "10F", "T2"),
            Leg("JQ32", "DPS", "SYD", d(2025, 2, 14), "21:30", 390, "787-8", "24A", "I", "T1"),
            Leg("JQ31", "SYD", "DPS", d(2025, 2, 8), "10:40", 385, "787-8", "23K", "T1", "I"),
        )
        return legs.map(::build)
    }

    /** Sample flights not already in [existing], so loading them twice adds nothing the second time. */
    fun toAdd(existing: List<FlightEntity>, now: Instant): List<FlightEntity> =
        FlightyImport.withoutDuplicates(create(now), existing).first
}
