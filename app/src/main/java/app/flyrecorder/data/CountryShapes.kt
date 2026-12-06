package app.flyrecorder.data

import java.io.DataInputStream
import java.io.InputStream

/** One country's outline: rings of interleaved lon, lat degrees. */
class CountryShape(val code: String, val rings: List<FloatArray>)

/**
 * Country outlines for the Map tab's "countries" style (`assets/countries.bin`, built by
 * `design/map/gen-countries.mjs` from Natural Earth 50m).
 */
class CountryShapes(val countries: List<CountryShape>) {
    companion object {
        fun read(input: InputStream): CountryShapes = DataInputStream(input.buffered()).use { s ->
            val magic = ByteArray(4).also(s::readFully)
            require(String(magic, Charsets.US_ASCII) == "CTRY") { "not a country file" }
            val count = s.readUnsignedShort()
            CountryShapes(List(count) {
                val code = ByteArray(2).also(s::readFully).toString(Charsets.US_ASCII)
                val rings = List(s.readUnsignedShort()) {
                    val n = s.readUnsignedShort()
                    FloatArray(n * 2) { s.readShort() / 180f }
                }
                CountryShape(code, rings)
            })
        }
    }
}
