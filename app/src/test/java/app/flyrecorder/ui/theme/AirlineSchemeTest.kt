package app.flyrecorder.ui.theme

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone must make the same colours as design/tokens/gen-colors.mjs (reference JSON made by that script). */
class AirlineSchemeTest {
    private val reference = Json.parseToJsonElement(
        javaClass.classLoader!!.getResource("airline-scheme-reference.json")!!.readText(),
    ).jsonObject

    private fun hex(argb: Int) = "#%06x".format(argb and 0xFFFFFF)

    private fun check(seedHex: String) {
        val seed = (0xFF000000 or seedHex.removePrefix("#").toLong(16)).toInt()
        for (mode in listOf("light", "dark")) {
            val want = reference[seedHex]!!.jsonObject[mode]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
            val got = AirlineScheme.roles(seed, dark = mode == "dark").mapValues { hex(it.value) }
            assertEquals("$seedHex $mode", want, got)
        }
    }

    @Test fun qantasMatchesTheTokenScript() {
        check("#E40000")
        val light = AirlineScheme.roles(0xFFE40000.toInt(), dark = false)
        assertEquals("#9d4336", hex(light.getValue("primary")))
        assertEquals("#ffac9f", hex(light.getValue("primaryContainer")))
    }

    /** The bundled Sky theme was made by the script too: the phone's generator must agree with it. */
    @Test fun skyMatchesTheTokenScript() = check("#3E6FD9")

    @Test fun greyBrandsAreNotUsable() {
        assertTrue(AirlineScheme.usable(0xFFE40000.toInt()))
        assertFalse(AirlineScheme.usable(0xFF000000.toInt()))
        assertFalse(AirlineScheme.usable(0xFF808080.toInt()))
        assertFalse(AirlineScheme.usable(0xFFFFFFFF.toInt()))
    }
}
