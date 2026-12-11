package app.flyrecorder.data.scan

import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airport
import app.flyrecorder.model.Cabin
import app.flyrecorder.ui.add.FlightDraft
import java.time.LocalDate
import java.time.Year
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** One flight leg decoded from an IATA Resolution 792 Bar Coded Boarding Pass (BCBP). */
data class BcbpLeg(
    val airlineIata: String,
    val flightNumber: String,
    val fromIata: String,
    val toIata: String,
    val julianDay: Int,
    val date: LocalDate?,
    val cabin: Cabin,
    val seat: String,
    val bookingRef: String,
)

/**
 * Pure parser for IATA Resolution 792 BCBP payloads (`M1`..`M9`).
 * Fixed-width fields are sliced by byte/character offset without trailing-space trimming.
 */
object BcbpParser {
    private const val MANDATORY_HEADER_LEN = 23
    private const val MANDATORY_LEG_LEN = 37
    private val iataRegex = Regex("^[A-Z]{3}$")
    private val flightNumRegex = Regex("^0*(\\d{1,4}[A-Z]?)$")
    private val seatRegex = Regex("^0*(\\d{1,3}[A-Z])$")

    fun parse(raw: String, referenceDate: LocalDate = LocalDate.now()): List<BcbpLeg> {
        val s = raw.trimStart('\r', '\n')
        if (s.length < MANDATORY_HEADER_LEN + MANDATORY_LEG_LEN) return emptyList()
        if (s[0] != 'M') return emptyList()
        val legCount = s[1].digitToIntOrNull() ?: return emptyList()
        if (legCount !in 1..9) return emptyList()

        val legs = mutableListOf<BcbpLeg>()
        var pos = MANDATORY_HEADER_LEN
        for (i in 0 until legCount) {
            if (pos + MANDATORY_LEG_LEN > s.length) break
            val block = s.substring(pos, pos + MANDATORY_LEG_LEN)
            val bookingRef = block.substring(0, 7).trim().uppercase()
            val fromIata = block.substring(7, 10).uppercase()
            val toIata = block.substring(10, 13).uppercase()
            val rawCarrier = block.substring(13, 16).trim().uppercase()
            val rawFlight = block.substring(16, 21).trim().uppercase()
            val julian = block.substring(21, 24).trim().toIntOrNull()
            val compartment = block[24]
            val rawSeat = block.substring(25, 29).trim().uppercase()
            val varSize = block.substring(35, 37).trim().toIntOrNull(16) ?: 0

            val airline = Airlines.resolveIata(rawCarrier)
            val flightNumber = flightNumRegex.matchEntire(rawFlight)?.groupValues?.get(1)
                ?.takeIf { num -> num.any { it in '1'..'9' } }

            if (iataRegex.matches(fromIata) &&
                iataRegex.matches(toIata) &&
                fromIata != toIata &&
                airline != null &&
                flightNumber != null
            ) {
                val julianDay = julian?.takeIf { it in 1..366 } ?: 0
                val date = if (julianDay in 1..366) resolveJulianDate(julianDay, referenceDate) else null
                val seat = seatRegex.matchEntire(rawSeat)?.groupValues?.get(1).orEmpty()
                legs += BcbpLeg(
                    airlineIata = airline,
                    flightNumber = flightNumber,
                    fromIata = fromIata,
                    toIata = toIata,
                    julianDay = julianDay,
                    date = date,
                    cabin = parseCabin(compartment),
                    seat = seat,
                    bookingRef = bookingRef.filter { it.isLetterOrDigit() },
                )
            }

            pos += MANDATORY_LEG_LEN + varSize.coerceAtLeast(0)
        }
        return legs
    }

    /** Picks the occurrence of [julianDay] in `[refYear-1..refYear+1]` closest to [referenceDate]. */
    internal fun resolveJulianDate(julianDay: Int, referenceDate: LocalDate): LocalDate? {
        val y = referenceDate.year
        return listOf(y - 1, y, y + 1)
            .filter { julianDay <= Year.of(it).length() }
            .map { Year.of(it).atDay(julianDay) }
            .minByOrNull { abs(ChronoUnit.DAYS.between(referenceDate, it)) }
    }

    internal fun parseCabin(code: Char): Cabin = when (code.uppercaseChar()) {
        'F', 'A', 'P', 'R' -> Cabin.First
        'C', 'J', 'D', 'I', 'Z' -> Cabin.Business
        'W', 'S', 'E' -> Cabin.PremiumEconomy
        else -> Cabin.Economy
    }
}

fun BcbpLeg.toDraft(airports: (String) -> Airport?): FlightDraft = FlightDraft(
    flightNumber = airlineIata + flightNumber,
    date = date,
    from = airports(fromIata),
    to = airports(toIata),
    seat = seat,
    cabin = cabin,
    bookingRef = bookingRef,
)
