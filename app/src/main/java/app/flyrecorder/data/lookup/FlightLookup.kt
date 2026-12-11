package app.flyrecorder.data.lookup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime

/** One leg of a flight as an airline schedules it. Times are local wall-clock times at each airport. */
data class LookupLeg(
    val date: LocalDate,
    val from: String,
    val to: String,
    val departure: LocalDateTime,
    val arrival: LocalDateTime,
    val departureTerminal: String? = null,
    val arrivalTerminal: String? = null,
    val gate: String? = null,
    val registration: String? = null,
)

sealed interface LookupResult {
    /** One entry per route the flight number flies (QF1 is SYD–SIN and SIN–LHR). */
    data class Found(val legs: List<LookupLeg>) : LookupResult
    data object NotFound : LookupResult
    data class Failed(val reason: String) : LookupResult
}

/**
 * AviationStack's real-time flights endpoint. The free plan only allows plain HTTP (see
 * network_security_config.xml), returns roughly the last day or two, and has 100 calls a month,
 * so results are cached for the app session.
 */
class FlightLookup(private val key: String) {
    val configured: Boolean get() = key.isNotBlank()

    private val cache = HashMap<String, LookupResult>()

    /** Returns legs already cached in this session for [code] shifted to [date], without making any network call. */
    fun peekCached(code: String, date: LocalDate): List<LookupLeg> {
        val cached = cache[code.uppercase()] as? LookupResult.Found ?: return emptyList()
        return (pickForDate(cached, date) as? LookupResult.Found)?.legs.orEmpty()
    }

    internal fun putCachedForTest(code: String, result: LookupResult) {
        cache[code.uppercase()] = result
    }

    suspend fun find(code: String, date: LocalDate): LookupResult {
        val c = code.uppercase()
        cache[c]?.let { return pickForDate(it, date) }
        if (!configured) return LookupResult.Failed("no key")
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val url = URL("http://api.aviationstack.com/v1/flights?access_key=$key&flight_iata=" + URLEncoder.encode(c, "UTF-8"))
                val conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 15_000 }
                try {
                    val body = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                    parseFlights(body, c)
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { LookupResult.Failed(it.message ?: it.javaClass.simpleName) }
        }
        if (result !is LookupResult.Failed) cache[c] = result
        return pickForDate(result, date)
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** All legs flown under [code] itself (codeshare listings are dropped), one per route, newest first. */
        fun parseFlights(body: String, code: String): LookupResult {
            val root = json.parseToJsonElement(body).jsonObject
            (root["error"] as? JsonObject)?.let { e ->
                return LookupResult.Failed(e.str("code") ?: e.str("message") ?: "error")
            }
            val legs = root["data"]?.jsonArray.orEmpty().mapNotNull { el ->
                val f = el.jsonObject
                val flight = f["flight"]?.obj() ?: return@mapNotNull null
                if (!flight.str("iata").equals(code, ignoreCase = true) || flight["codeshared"]?.obj() != null) return@mapNotNull null
                val dep = f["departure"]?.obj() ?: return@mapNotNull null
                val arr = f["arrival"]?.obj() ?: return@mapNotNull null
                LookupLeg(
                    date = f.str("flight_date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null,
                    from = dep.str("iata")?.uppercase() ?: return@mapNotNull null,
                    to = arr.str("iata")?.uppercase() ?: return@mapNotNull null,
                    departure = dep.str("scheduled")?.let(::localTime) ?: return@mapNotNull null,
                    arrival = arr.str("scheduled")?.let(::localTime) ?: return@mapNotNull null,
                    departureTerminal = dep.str("terminal"),
                    arrivalTerminal = arr.str("terminal"),
                    gate = dep.str("gate"),
                    registration = f["aircraft"]?.obj()?.str("registration"),
                )
            }
            if (legs.isEmpty()) return LookupResult.NotFound
            return LookupResult.Found(legs.sortedByDescending { it.departure }.distinctBy { it.from to it.to })
        }

        /**
         * Legs for [date]. A leg seen on another day keeps its times (schedules rarely change day to day)
         * but drops the day-specific gate and aircraft, which belonged to that other day.
         */
        fun pickForDate(result: LookupResult, date: LocalDate): LookupResult {
            if (result !is LookupResult.Found) return result
            return LookupResult.Found(
                result.legs.map { leg ->
                    if (leg.date == date) leg else {
                        val shift = java.time.temporal.ChronoUnit.DAYS.between(leg.departure.toLocalDate(), date)
                        leg.copy(
                            date = date,
                            departure = leg.departure.plusDays(shift),
                            arrival = leg.arrival.plusDays(shift),
                            gate = null,
                            registration = null,
                        )
                    }
                }.sortedBy { it.departure },
            )
        }

        /** AviationStack labels local times "+00:00"; the wall-clock part is what we want. */
        internal fun localTime(v: String): LocalDateTime? = runCatching { LocalDateTime.parse(v.take(19)) }.getOrNull()

        private fun JsonElement.obj(): JsonObject? = if (this is JsonObject) this else null
        private fun JsonObject.str(name: String): String? =
            this[name]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
    }
}
