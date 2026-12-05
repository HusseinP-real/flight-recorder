package app.flyrecorder.data

import java.time.ZoneId

data class Airport(
    val iata: String,
    val city: String,
    val name: String,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val zone: ZoneId,
)

/**
 * Bundled airport reference data. A small hand-picked set for now (Australian domestic network
 * plus common long-haul destinations); to be replaced by a full dataset or the flight data API.
 */
object Airports {
    private fun a(iata: String, city: String, name: String, cc: String, lat: Double, lon: Double, zone: String) =
        Airport(iata, city, name, cc, lat, lon, ZoneId.of(zone))

    private val byCode = listOf(
        a("SYD", "Sydney", "Kingsford Smith", "AU", -33.9461, 151.1772, "Australia/Sydney"),
        a("MEL", "Melbourne", "Tullamarine", "AU", -37.6690, 144.8410, "Australia/Melbourne"),
        a("BNE", "Brisbane", "Brisbane", "AU", -27.3842, 153.1175, "Australia/Brisbane"),
        a("PER", "Perth", "Perth", "AU", -31.9403, 115.9670, "Australia/Perth"),
        a("ADL", "Adelaide", "Adelaide", "AU", -34.9450, 138.5306, "Australia/Adelaide"),
        a("CBR", "Canberra", "Canberra", "AU", -35.3069, 149.1950, "Australia/Sydney"),
        a("HBA", "Hobart", "Hobart", "AU", -42.8361, 147.5103, "Australia/Hobart"),
        a("OOL", "Gold Coast", "Gold Coast", "AU", -28.1644, 153.5047, "Australia/Brisbane"),
        a("CNS", "Cairns", "Cairns", "AU", -16.8858, 145.7553, "Australia/Brisbane"),
        a("DRW", "Darwin", "Darwin", "AU", -12.4147, 130.8767, "Australia/Darwin"),
        a("AKL", "Auckland", "Auckland", "NZ", -37.0081, 174.7917, "Pacific/Auckland"),
        a("NAN", "Nadi", "Nadi", "FJ", -17.7554, 177.4434, "Pacific/Fiji"),
        a("DPS", "Bali", "Ngurah Rai", "ID", -8.7482, 115.1672, "Asia/Makassar"),
        a("SIN", "Singapore", "Changi", "SG", 1.3644, 103.9915, "Asia/Singapore"),
        a("HKG", "Hong Kong", "Hong Kong", "HK", 22.3080, 113.9185, "Asia/Hong_Kong"),
        a("PVG", "Shanghai", "Pudong", "CN", 31.1443, 121.8083, "Asia/Shanghai"),
        a("PEK", "Beijing", "Capital", "CN", 40.0799, 116.6031, "Asia/Shanghai"),
        a("CAN", "Guangzhou", "Baiyun", "CN", 23.3924, 113.2988, "Asia/Shanghai"),
        a("HND", "Tokyo", "Haneda", "JP", 35.5523, 139.7798, "Asia/Tokyo"),
        a("NRT", "Tokyo", "Narita", "JP", 35.7720, 140.3929, "Asia/Tokyo"),
        a("DXB", "Dubai", "Dubai", "AE", 25.2532, 55.3657, "Asia/Dubai"),
        a("LHR", "London", "Heathrow", "GB", 51.4700, -0.4543, "Europe/London"),
        a("LAX", "Los Angeles", "Los Angeles", "US", 33.9416, -118.4085, "America/Los_Angeles"),
    ).associateBy { it.iata }

    operator fun get(iata: String): Airport? = byCode[iata.uppercase()]

    val all: Collection<Airport> get() = byCode.values

    /** Autocomplete: exact code first, then code prefix, city prefix, then any name/city match. */
    fun search(query: String, limit: Int = 6): List<Airport> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        fun rank(a: Airport): Int? = when {
            a.iata.equals(q, ignoreCase = true) -> 0
            a.iata.startsWith(q, ignoreCase = true) -> 1
            a.city.startsWith(q, ignoreCase = true) -> 2
            a.name.startsWith(q, ignoreCase = true) -> 3
            a.city.contains(q, ignoreCase = true) || a.name.contains(q, ignoreCase = true) -> 4
            else -> null
        }
        return byCode.values
            .mapNotNull { a -> rank(a)?.let { it to a } }
            .sortedWith(compareBy({ it.first }, { it.second.iata }))
            .take(limit)
            .map { it.second }
    }
}

object Airlines {
    private val names = mapOf(
        "QF" to "Qantas",
        "VA" to "Virgin Australia",
        "JQ" to "Jetstar",
        "ZL" to "Rex",
        "NZ" to "Air New Zealand",
        "FJ" to "Fiji Airways",
        "SQ" to "Singapore Airlines",
        "CX" to "Cathay Pacific",
        "NH" to "ANA",
        "JL" to "Japan Airlines",
        "EK" to "Emirates",
        "MU" to "China Eastern",
        "CA" to "Air China",
        "CZ" to "China Southern",
        "UA" to "United",
        "DL" to "Delta",
    )

    fun name(iata: String): String = names[iata.uppercase()] ?: iata.uppercase()
}
