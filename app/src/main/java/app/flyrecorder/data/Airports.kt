package app.flyrecorder.data

import java.io.InputStream
import java.time.ZoneId

data class Airport(
    val iata: String,
    val city: String,
    val name: String,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val zone: ZoneId,
    /** True when [name] is already a complete airport name (bundled data), not a short curated label. */
    val fullName: Boolean = false,
) {
    /** "Melbourne Tullamarine" for curated short names; dataset names ("Melbourne Avalon") as they are. */
    val displayName: String
        get() = if (fullName || name.contains(city, ignoreCase = true)) name else "$city $name"
}

/** Rough airport size from the bundled dataset; used to rank search results. */
enum class AirportSize { Large, Medium, Small }

/** Lookup + autocomplete over a fixed set of airports. Earlier entries win on duplicate codes. */
class AirportIndex(airports: List<Pair<Airport, AirportSize>>) {
    private val byCode: Map<String, Pair<Airport, AirportSize>> =
        LinkedHashMap<String, Pair<Airport, AirportSize>>().apply { airports.forEach { putIfAbsent(it.first.iata, it) } }

    operator fun get(iata: String): Airport? = byCode[iata.uppercase()]?.first

    val all: List<Airport> get() = byCode.values.map { it.first }

    val size: Int get() = byCode.size

    /**
     * Autocomplete: exact code first; then code / city / name prefixes; then any substring match.
     * Within a tier, bigger airports come first so "mel" lists Avalon before Melbourne, Florida.
     */
    fun search(query: String, limit: Int = 6): List<Airport> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        fun rank(a: Airport): Int? = when {
            a.iata.equals(q, ignoreCase = true) -> 0
            a.iata.startsWith(q, ignoreCase = true) ||
                a.city.startsWith(q, ignoreCase = true) ||
                a.name.startsWith(q, ignoreCase = true) -> 1
            q.length >= 3 && (a.city.contains(q, ignoreCase = true) || a.name.contains(q, ignoreCase = true)) -> 2
            else -> null
        }
        return byCode.values
            .mapNotNull { (a, size) -> rank(a)?.let { Triple(it, size, a) } }
            .sortedWith(compareBy({ it.first }, { it.second }, { it.third.iata }))
            .take(limit)
            .map { it.third }
    }

    companion object {
        /**
         * Parses the bundled `airports.tsv` (see design/airports/gen_airports.py):
         * `iata name city country lat lon tz size`, with a header row. Bad rows are skipped.
         */
        fun parseTsv(lines: Sequence<String>): List<Pair<Airport, AirportSize>> {
            // ~350 distinct zones across 4000 rows; ZoneId.of is slow enough on-device to be worth caching.
            val zones = HashMap<String, ZoneId?>()
            return lines.drop(1).mapNotNull { line -> parseRow(line, zones) }.toList()
        }

        private fun parseRow(line: String, zones: MutableMap<String, ZoneId?>): Pair<Airport, AirportSize>? {
            val f = line.split('\t')
            if (f.size < 8) return null
            val zone = zones.getOrPut(f[6]) { runCatching { ZoneId.of(f[6]) }.getOrNull() } ?: return null
            val lat = f[4].toDoubleOrNull() ?: return null
            val lon = f[5].toDoubleOrNull() ?: return null
            val size = when (f[7]) { "L" -> AirportSize.Large; "M" -> AirportSize.Medium; else -> AirportSize.Small }
            return Airport(f[0], f[2], f[1], f[3], lat, lon, zone, fullName = true) to size
        }
    }
}

/**
 * Airport reference data: a hand-tuned set (short display names) layered over the full
 * OurAirports-derived list bundled in assets. Until [install] is called (e.g. in JVM tests)
 * only the hand-tuned set is available.
 */
object Airports {
    private fun a(iata: String, city: String, name: String, cc: String, lat: Double, lon: Double, zone: String) =
        Airport(iata, city, name, cc, lat, lon, ZoneId.of(zone)) to AirportSize.Large

    private val curated = listOf(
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
    )

    @Volatile private var source: (() -> InputStream)? = null

    /** Registers the bundled dataset; it is read lazily on first lookup. */
    fun install(open: () -> InputStream) {
        source = open
    }

    private val index: AirportIndex by lazy {
        val bundled = source?.let { open ->
            runCatching { open().bufferedReader().useLines { AirportIndex.parseTsv(it) } }.getOrDefault(emptyList())
        }.orEmpty()
        AirportIndex(curated + bundled)
    }

    private val curatedByCode = curated.associate { it.first.iata to it.first }

    /** Curated airports resolve without waiting for the bundled list to load. */
    operator fun get(iata: String): Airport? = curatedByCode[iata.uppercase()] ?: index[iata]

    val all: List<Airport> get() = index.all

    fun search(query: String, limit: Int = 6): List<Airport> = index.search(query, limit)
}

/** Airline reference: IATA code, ICAO code and display name for common carriers. */
object Airlines {
    private class Carrier(val iata: String, val icao: String, val name: String)

    private val carriers = listOf(
        Carrier("QF", "QFA", "Qantas"), Carrier("VA", "VOZ", "Virgin Australia"), Carrier("JQ", "JST", "Jetstar"),
        Carrier("ZL", "RXA", "Rex"), Carrier("QQ", "UTY", "Alliance Airlines"), Carrier("NZ", "ANZ", "Air New Zealand"),
        Carrier("FJ", "FJI", "Fiji Airways"), Carrier("NF", "AVN", "Air Vanuatu"), Carrier("PX", "ANG", "Air Niugini"),
        Carrier("SB", "ACI", "Aircalin"), Carrier("TN", "THT", "Air Tahiti Nui"), Carrier("IE", "SOL", "Solomon Airlines"),
        Carrier("SQ", "SIA", "Singapore Airlines"), Carrier("TR", "TGW", "Scoot"), Carrier("CX", "CPA", "Cathay Pacific"),
        Carrier("UO", "HKE", "HK Express"), Carrier("NH", "ANA", "ANA"), Carrier("JL", "JAL", "Japan Airlines"),
        Carrier("MM", "APJ", "Peach"), Carrier("EK", "UAE", "Emirates"), Carrier("QR", "QTR", "Qatar Airways"),
        Carrier("EY", "ETD", "Etihad"), Carrier("MU", "CES", "China Eastern"), Carrier("CA", "CCA", "Air China"),
        Carrier("CZ", "CSN", "China Southern"), Carrier("HU", "CHH", "Hainan Airlines"), Carrier("FM", "CSH", "Shanghai Airlines"),
        Carrier("3U", "CSC", "Sichuan Airlines"), Carrier("ZH", "CSZ", "Shenzhen Airlines"), Carrier("MF", "CXA", "Xiamen Air"),
        Carrier("9C", "CQH", "Spring Airlines"), Carrier("HO", "DKH", "Juneyao Air"),
        Carrier("A6", "OTC", "Air Travel"), Carrier("KY", "KNA", "Kunming Airlines"), Carrier("8L", "LKE", "Lucky Air"),
        Carrier("GJ", "CDC", "Loong Air"), Carrier("TV", "TBA", "Tibet Airlines"), Carrier("PN", "CHB", "West Air"),
        Carrier("EU", "UEA", "Chengdu Airlines"), Carrier("SC", "CDG", "Shandong Airlines"), Carrier("JD", "CBJ", "Capital Airlines"),
        Carrier("GS", "GCR", "Tianjin Airlines"), Carrier("QW", "QDA", "Qingdao Airlines"), Carrier("G5", "HXA", "China Express"),
        Carrier("HX", "CRK", "Hong Kong Airlines"), Carrier("NX", "AMU", "Air Macau"), Carrier("CI", "CAL", "China Airlines"),
        Carrier("BR", "EVA", "EVA Air"), Carrier("JX", "SJX", "Starlux"), Carrier("KE", "KAL", "Korean Air"),
        Carrier("OZ", "AAR", "Asiana"), Carrier("TG", "THA", "Thai Airways"), Carrier("VN", "HVN", "Vietnam Airlines"),
        Carrier("VJ", "VJC", "VietJet"), Carrier("MH", "MAS", "Malaysia Airlines"), Carrier("AK", "AXM", "AirAsia"),
        Carrier("D7", "XAX", "AirAsia X"), Carrier("GA", "GIA", "Garuda Indonesia"), Carrier("PR", "PAL", "Philippine Airlines"),
        Carrier("5J", "CEB", "Cebu Pacific"), Carrier("AI", "AIC", "Air India"), Carrier("6E", "IGO", "IndiGo"),
        Carrier("UL", "ALK", "SriLankan"), Carrier("UA", "UAL", "United"), Carrier("DL", "DAL", "Delta"),
        Carrier("AA", "AAL", "American Airlines"), Carrier("AS", "ASA", "Alaska Airlines"), Carrier("WN", "SWA", "Southwest"),
        Carrier("B6", "JBU", "JetBlue"), Carrier("HA", "HAL", "Hawaiian Airlines"), Carrier("AC", "ACA", "Air Canada"),
        Carrier("WS", "WJA", "WestJet"), Carrier("BA", "BAW", "British Airways"), Carrier("VS", "VIR", "Virgin Atlantic"),
        Carrier("AF", "AFR", "Air France"), Carrier("KL", "KLM", "KLM"), Carrier("LH", "DLH", "Lufthansa"),
        Carrier("LX", "SWR", "Swiss"), Carrier("OS", "AUA", "Austrian"), Carrier("SK", "SAS", "SAS"),
        Carrier("AY", "FIN", "Finnair"), Carrier("IB", "IBE", "Iberia"), Carrier("TK", "THY", "Turkish Airlines"),
        Carrier("U2", "EZY", "easyJet"), Carrier("FR", "RYR", "Ryanair"), Carrier("LA", "LAN", "LATAM"),
        Carrier("SA", "SAA", "South African Airways"), Carrier("ET", "ETH", "Ethiopian Airlines"),
    )
    private val byIata = carriers.associateBy { it.iata }
    private val byIcao = carriers.associateBy { it.icao }
    private val byName = carriers.associateBy { it.name.lowercase() }

    fun name(iata: String): String = byIata[iata.uppercase()]?.name ?: iata.uppercase()

    fun isKnown(code: String): Boolean {
        val up = code.uppercase()
        return up in byIata || up in byIcao
    }

    /**
     * Best-effort IATA code from whatever an export puts in its airline column:
     * an IATA code, an ICAO code, or a carrier name. Null when it can't be resolved.
     */
    fun resolveIata(value: String): String? {
        val v = value.trim()
        if (v.isEmpty()) return null
        val up = v.uppercase()
        byIata[up]?.let { return it.iata }
        byIcao[up]?.let { return it.iata }
        byName[v.lowercase()]?.let { return it.iata }
        return if (up.length == 2 && up.all { it.isLetterOrDigit() }) up else null
    }
}
