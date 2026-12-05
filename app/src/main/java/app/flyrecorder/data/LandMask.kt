package app.flyrecorder.data

import java.io.InputStream
import kotlin.math.floor

/**
 * Land/sea grid for the dotted world map (`assets/land.bin`, built by `design/map/gen-landmask.mjs`).
 * Rows run from 90°N southwards, columns from 180°W eastwards, bits packed MSB-first.
 */
class LandMask(private val cols: Int, private val rows: Int, private val bits: ByteArray) {
    private val stepLon = 360.0 / cols
    private val stepLat = 180.0 / rows

    fun isLand(lat: Double, lon: Double): Boolean {
        if (lat >= 90 || lat < -90) return false
        val r = floor((90 - lat) / stepLat).toInt().coerceIn(0, rows - 1)
        val wrapped = ((lon + 180) % 360 + 360) % 360
        val c = floor(wrapped / stepLon).toInt().coerceIn(0, cols - 1)
        val i = r * cols + c
        return bits[i shr 3].toInt() and (0x80 ushr (i and 7)) != 0
    }

    companion object {
        fun read(input: InputStream): LandMask = input.use { s ->
            val all = s.readBytes()
            require(String(all, 0, 4, Charsets.US_ASCII) == "LAND") { "not a land mask" }
            val cols = (all[4].toInt() and 0xff shl 8) or (all[5].toInt() and 0xff)
            val rows = (all[6].toInt() and 0xff shl 8) or (all[7].toInt() and 0xff)
            LandMask(cols, rows, all.copyOfRange(8, all.size))
        }
    }
}
