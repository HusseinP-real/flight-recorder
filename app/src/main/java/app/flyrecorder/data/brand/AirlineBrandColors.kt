package app.flyrecorder.data.brand

/**
 * Brand colours of common airlines (Australia, China and the carriers often flown from there),
 * by IATA code: the main colour of each livery or logo, as ARGB. Approximate, from public brand
 * material; correct any that look off. Airlines not listed get a colour picked from their logo.
 * Black, grey and white brands (Air New Zealand, for one) are listed so they don't fall through
 * to logo picking; they then keep the user's theme (AirlineScheme.MIN_CHROMA).
 */
object AirlineBrandColors {
    private val table: Map<String, Long> = mapOf(
        // Australia and the Pacific
        "QF" to 0xFFE40000, // Qantas red
        "JQ" to 0xFFFF5115, // Jetstar orange
        "VA" to 0xFFE1163C, // Virgin Australia red
        "ZL" to 0xFF00467F, // Rex navy
        "NZ" to 0xFF000000, // Air New Zealand black
        "FJ" to 0xFF2C6E8F, // Fiji Airways teal
        // Greater China
        "CA" to 0xFFE30613, // Air China red
        "MU" to 0xFF1C3F94, // China Eastern blue
        "CZ" to 0xFF0066B3, // China Southern blue
        "HU" to 0xFFD7000F, // Hainan red
        "FM" to 0xFFD9261C, // Shanghai Airlines red
        "3U" to 0xFFC8102E, // Sichuan Airlines red
        "ZH" to 0xFFC8102E, // Shenzhen Airlines red
        "MF" to 0xFF0068B7, // Xiamen Air blue
        "SC" to 0xFF0057A8, // Shandong Airlines blue
        "HO" to 0xFFB4232D, // Juneyao red
        "9C" to 0xFF3BB54A, // Spring green
        "JD" to 0xFFB5121B, // Capital Airlines red
        "GS" to 0xFF8C1D40, // Tianjin Airlines claret
        "CX" to 0xFF006564, // Cathay Pacific jade
        "UO" to 0xFF8E268C, // HK Express purple
        "HX" to 0xFFE60012, // Hong Kong Airlines red
        "CI" to 0xFFD6006E, // China Airlines plum
        "BR" to 0xFF00805F, // EVA green
        "JX" to 0xFFB59A5B, // Starlux gold
        // Asia
        "SQ" to 0xFF1D2F6F, // Singapore Airlines navy
        "TR" to 0xFFFFD200, // Scoot yellow
        "NH" to 0xFF13448F, // ANA blue
        "JL" to 0xFFCC0000, // JAL red
        "KE" to 0xFF00A0E3, // Korean Air sky blue
        "OZ" to 0xFF8D8D8D, // Asiana grey
        "TG" to 0xFF5C2D91, // Thai purple
        "VN" to 0xFF006885, // Vietnam Airlines teal
        "MH" to 0xFF00305F, // Malaysia Airlines navy
        "AK" to 0xFFFF0000, // AirAsia red
        "GA" to 0xFF00A4B6, // Garuda teal
        "PR" to 0xFF003D7C, // Philippine Airlines blue
        "AI" to 0xFFDA1F26, // Air India red
        // Middle East, Europe and the Americas
        "EK" to 0xFFD71921, // Emirates red
        "QR" to 0xFF5C0632, // Qatar burgundy
        "EY" to 0xFFBD8B13, // Etihad gold
        "TK" to 0xFFC70A0C, // Turkish red
        "BA" to 0xFF075AAA, // British Airways blue
        "LH" to 0xFF05164D, // Lufthansa navy
        "AF" to 0xFF002157, // Air France navy
        "KL" to 0xFF00A1DE, // KLM blue
        "UA" to 0xFF002244, // United navy
        "DL" to 0xFFE01933, // Delta red
        "AA" to 0xFF0078D2, // American blue
        "AC" to 0xFFF01428, // Air Canada red
    )

    /** The listed brand colour, or null when the airline isn't in the table. */
    operator fun get(iata: String): Int? = table[iata.uppercase()]?.toInt()
}
