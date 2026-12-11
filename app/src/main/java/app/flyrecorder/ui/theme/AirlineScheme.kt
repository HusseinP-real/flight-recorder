package app.flyrecorder.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.blend.Blend
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.ContrastCurve
import com.materialkolor.dynamiccolor.ToneDeltaPair
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.SchemeExpressive
import java.util.concurrent.ConcurrentHashMap

/**
 * Colour schemes generated on the phone from a seed colour (an airline's brand colour), the same way
 * design/tokens/gen-colors.mjs makes the bundled ones: SchemeExpressive, SPEC_2025, status colours
 * harmonised toward the new primary. Don't tune colours here: the script is the reference, and
 * AirlineSchemeTest checks Qantas against its output.
 */
object AirlineScheme {
    /** Below this HCT chroma a brand is black, grey or white: it would give an unrelated theme. */
    const val MIN_CHROMA = 16.0

    private val ON_TIME = 0xFF4CA02A.toInt()
    private val DELAYED = 0xFFD99A1E.toInt()

    /** Every role, as gen-colors.mjs names it, to its ARGB colour. */
    fun roles(seed: Int, dark: Boolean): Map<String, Int> {
        val scheme = SchemeExpressive(Hct.fromInt(seed), dark, 0.0, ColorSpec.SpecVersion.SPEC_2025, DynamicScheme.Platform.PHONE)
        val mdc = MaterialDynamicColors()
        val out = LinkedHashMap<String, Int>()
        fun put(name: String, c: DynamicColor) { out[name] = c.getArgb(scheme) }
        val primary = if (dark) ScriptDarkPrimary(mdc) else null
        put("primary", primary?.primary ?: mdc.primary); put("onPrimary", primary?.onPrimary ?: mdc.onPrimary)
        put("primaryContainer", primary?.container ?: mdc.primaryContainer)
        put("onPrimaryContainer", primary?.onContainer ?: mdc.onPrimaryContainer)
        put("inversePrimary", mdc.inversePrimary)
        put("secondary", mdc.secondary); put("onSecondary", mdc.onSecondary)
        put("secondaryContainer", mdc.secondaryContainer); put("onSecondaryContainer", mdc.onSecondaryContainer)
        put("tertiary", mdc.tertiary); put("onTertiary", mdc.onTertiary)
        put("tertiaryContainer", mdc.tertiaryContainer); put("onTertiaryContainer", mdc.onTertiaryContainer)
        put("error", mdc.error); put("onError", mdc.onError)
        put("errorContainer", mdc.errorContainer); put("onErrorContainer", mdc.onErrorContainer)
        put("surface", mdc.surface); put("surfaceDim", mdc.surfaceDim); put("surfaceBright", mdc.surfaceBright)
        put("surfaceContainerLowest", mdc.surfaceContainerLowest); put("surfaceContainerLow", mdc.surfaceContainerLow)
        put("surfaceContainer", mdc.surfaceContainer); put("surfaceContainerHigh", mdc.surfaceContainerHigh)
        put("surfaceContainerHighest", mdc.surfaceContainerHighest)
        put("onSurface", mdc.onSurface); put("surfaceVariant", mdc.surfaceVariant); put("onSurfaceVariant", mdc.onSurfaceVariant)
        put("outline", mdc.outline); put("outlineVariant", mdc.outlineVariant)
        put("inverseSurface", mdc.inverseSurface); put("inverseOnSurface", mdc.inverseOnSurface)
        put("scrim", mdc.scrim)

        val prim = scheme.primaryPalette.keyColor.toInt()
        val tones = if (dark) listOf("Accent" to 80, "OnAccent" to 20, "Container" to 30, "OnContainer" to 90)
        else listOf("Accent" to 40, "OnAccent" to 100, "Container" to 90, "OnContainer" to 30)
        for ((name, hex) in listOf("onTime" to ON_TIME, "delayed" to DELAYED)) {
            val p = TonalPalette.fromInt(Blend.harmonize(hex, prim))
            for ((suffix, t) in tones) out[name + suffix] = p.tone(t)
        }
        return out
    }

    /**
     * Dark primary roles as gen-colors.mjs makes them. The script's library (JS 0.4.0) picks the
     * dark Expressive primaryContainer at the tone of most chroma (30–93); later ports pick the least
     * (a darker container). Our bundled themes and the Figma variables come from the script, so the
     * phone follows it. Everything else comes straight from the library.
     */
    private class ScriptDarkPrimary(mdc: MaterialDynamicColors) {
        private val palette: (DynamicScheme) -> TonalPalette = { it.primaryPalette }
        private val surface: (DynamicScheme) -> DynamicColor = { mdc.highestSurface(it) }

        val container: DynamicColor = DynamicColor(
            name = "primary_container",
            palette = palette,
            isBackground = true,
            background = surface,
            tone = { tMaxC(it.primaryPalette, 30.0, 93.0) },
            contrastCurve = { if (it.contrastLevel > 0) ContrastCurve(1.5, 1.5, 3.0, 5.5) else null },
        )

        val primary: DynamicColor = DynamicColor(
            name = "primary",
            palette = palette,
            isBackground = true,
            background = surface,
            tone = {
                val hue = it.primaryPalette.hue
                tMaxC(it.primaryPalette, 0.0, if (Hct.isYellow(hue)) 25.0 else if (Hct.isCyan(hue)) 88.0 else 98.0)
            },
            contrastCurve = { ContrastCurve(4.5, 4.5, 7.0, 11.0) },
            toneDeltaPair = {
                ToneDeltaPair(container, self, 5.0, ToneDeltaPair.TonePolarity.RELATIVE_LIGHTER, true, ToneDeltaPair.DeltaConstraint.FARTHER)
            },
        )
        private val self get() = primary

        val onPrimary = DynamicColor(
            name = "on_primary", palette = palette, background = { primary },
            contrastCurve = { ContrastCurve(6.0, 6.0, 7.0, 11.0) },
        )
        val onContainer = DynamicColor(
            name = "on_primary_container", palette = palette, background = { container },
            contrastCurve = { ContrastCurve(6.0, 6.0, 7.0, 11.0) },
        )

        /** The tone with the most chroma, searching down from 100 (as in the script). */
        private fun tMaxC(p: TonalPalette, lower: Double, upper: Double): Double {
            var tone = 100.0
            var answer = tone
            var best = Hct.from(p.hue, p.chroma, answer)
            while (best.chroma < p.chroma && tone in 0.0..100.0) {
                tone -= 1.0
                val candidate = Hct.from(p.hue, p.chroma, tone)
                if (best.chroma < candidate.chroma) { best = candidate; answer = tone }
            }
            return answer.coerceIn(lower, upper)
        }
    }

    /** False for black, grey and white brands (and anything else too grey to make a theme from). */
    fun usable(seed: Int): Boolean = Hct.fromInt(seed).chroma >= MIN_CHROMA

    data class Generated(val colors: ColorScheme, val status: FlightStatusColors)

    private val cache = ConcurrentHashMap<Pair<Int, Boolean>, Generated>()

    /** The Compose theme for [seed], made once per seed and mode. */
    fun generate(seed: Int, dark: Boolean): Generated = cache.getOrPut(seed to dark) {
        val r = roles(seed, dark).mapValues { (_, v) -> Color(v) }
        fun c(name: String) = r.getValue(name)
        // Start from the right base so anything we don't set keeps a sensible default.
        val base = if (dark) darkColorScheme() else lightColorScheme()
        val colors = base.copy(
            primary = c("primary"), onPrimary = c("onPrimary"),
            primaryContainer = c("primaryContainer"), onPrimaryContainer = c("onPrimaryContainer"),
            inversePrimary = c("inversePrimary"),
            secondary = c("secondary"), onSecondary = c("onSecondary"),
            secondaryContainer = c("secondaryContainer"), onSecondaryContainer = c("onSecondaryContainer"),
            tertiary = c("tertiary"), onTertiary = c("onTertiary"),
            tertiaryContainer = c("tertiaryContainer"), onTertiaryContainer = c("onTertiaryContainer"),
            background = c("surface"), onBackground = c("onSurface"),
            surface = c("surface"), onSurface = c("onSurface"),
            surfaceVariant = c("surfaceVariant"), onSurfaceVariant = c("onSurfaceVariant"),
            surfaceTint = c("primary"),
            inverseSurface = c("inverseSurface"), inverseOnSurface = c("inverseOnSurface"),
            error = c("error"), onError = c("onError"),
            errorContainer = c("errorContainer"), onErrorContainer = c("onErrorContainer"),
            outline = c("outline"), outlineVariant = c("outlineVariant"), scrim = c("scrim"),
            surfaceBright = c("surfaceBright"), surfaceDim = c("surfaceDim"),
            surfaceContainer = c("surfaceContainer"), surfaceContainerHigh = c("surfaceContainerHigh"),
            surfaceContainerHighest = c("surfaceContainerHighest"), surfaceContainerLow = c("surfaceContainerLow"),
            surfaceContainerLowest = c("surfaceContainerLowest"),
        )
        Generated(
            colors = colors,
            status = FlightStatusColors(
                onTimeAccent = c("onTimeAccent"), onTimeOnAccent = c("onTimeOnAccent"),
                onTimeContainer = c("onTimeContainer"), onTimeOnContainer = c("onTimeOnContainer"),
                delayedAccent = c("delayedAccent"), delayedOnAccent = c("delayedOnAccent"),
                delayedContainer = c("delayedContainer"), delayedOnContainer = c("delayedOnContainer"),
            ),
        )
    }
}
