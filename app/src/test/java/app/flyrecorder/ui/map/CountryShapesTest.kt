package app.flyrecorder.ui.map

import app.flyrecorder.data.CountryShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.abs

class CountryShapesTest {
    @Test fun readsTheFileFormat() {
        val bytes = ByteArrayOutputStream().also { b ->
            DataOutputStream(b).run {
                writeBytes("CTRY"); writeShort(1)
                writeBytes("AU"); writeShort(1); writeShort(2)
                writeShort(151 * 180); writeShort(-34 * 180)
                writeShort(115 * 180); writeShort(-32 * 180)
            }
        }.toByteArray()
        val shapes = CountryShapes.read(bytes.inputStream())
        assertEquals("AU", shapes.countries.single().code)
        assertEquals(listOf(151f, -34f, 115f, -32f), shapes.countries.single().rings.single().toList())
    }

    @Test fun bundledAssetHasTheCountriesWeFly() {
        val file = listOf("src/main/assets/countries.bin", "app/src/main/assets/countries.bin").map(::File).first { it.exists() }
        val codes = CountryShapes.read(file.inputStream()).countries.map { it.code }.toSet()
        assertTrue(codes.containsAll(listOf("AU", "NZ", "SG", "US", "GB", "CN", "JP", "RU", "FJ")))
    }

    @Test fun ringAcrossTheSeamStaysInOnePiece() {
        // Centred on 0°: Fiji-like ring crossing 180°.
        val p = MercatorProjection(0.0)
        val ring = floatArrayOf(179f, -17f, -179f, -17f, -179f, -18f, 179f, -18f)
        val xs = p.unwrappedRing(ring).filterIndexed { i, _ -> i % 2 == 0 }
        xs.zipWithNext().forEach { (a, b) -> assertTrue(abs(b - a) < 0.1) }
        assertTrue(xs.any { it > PI }) // the part past the seam; drawn again shifted by -2π
    }

    @Test fun ringAwayFromTheSeamMatchesTheProjection() {
        val p = MercatorProjection(135.0)
        val out = p.unwrappedRing(floatArrayOf(151.2f, -33.9f))
        val w = p.project(LatLon(-33.9, 151.2))
        assertEquals(w.x, out[0].toDouble(), 1e-5)
        assertEquals(w.y, out[1].toDouble(), 1e-5)
    }
}
