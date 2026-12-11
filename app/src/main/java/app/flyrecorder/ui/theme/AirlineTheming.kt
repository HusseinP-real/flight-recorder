package app.flyrecorder.ui.theme

import app.flyrecorder.data.FlightEntity
import app.flyrecorder.model.FlightStatus
import java.time.Instant

/** Settings → Appearance → Airline colours. */
enum class AirlineColourMode { Off, FlightPages, WholeApp }

/**
 * Which airline's colours to use where (spec §1.5). Pure, so it's tested on the JVM; turning an
 * airline into a colour (AirlineColors) and a colour into a theme (AirlineScheme) happen elsewhere.
 */
object AirlineTheming {
    /** The next flight still to come (not landed, not cancelled), soonest departure first. */
    fun nextFlight(flights: List<FlightEntity>, now: Instant): FlightEntity? = flights
        .filter { (it.arrivalActual ?: it.arrivalScheduled) > now && it.status != FlightStatus.Cancelled }
        .minByOrNull { it.departureScheduled }

    /** The airline the whole app follows: the next flight's in "Whole app", otherwise none (the user's theme). */
    fun appAirline(mode: AirlineColourMode, flights: List<FlightEntity>, now: Instant): String? =
        if (mode == AirlineColourMode.WholeApp) nextFlight(flights, now)?.airlineIata else null

    /**
     * The airline a flight page (detail, share card and what opens from them) uses: its own flight's
     * in both "Flight pages" and "Whole app", none when off.
     */
    fun pageAirline(mode: AirlineColourMode, flightAirline: String?): String? =
        if (mode == AirlineColourMode.Off) null else flightAirline?.takeIf { it.isNotBlank() }

    /** A brand colour worth making a theme from, or null to keep the user's theme (grey, black, white, unknown). */
    fun usableSeed(brand: Int?): Int? = brand?.takeIf(AirlineScheme::usable)
}
