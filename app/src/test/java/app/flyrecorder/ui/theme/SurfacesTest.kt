package app.flyrecorder.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfacesTest {
    private val fine = SurfaceConditions()

    @Test fun solidStaysSolid() {
        assertEquals(SurfaceStyle.Solid, effectiveSurfaceStyle(SurfaceStyle.Solid, fine))
        assertEquals(SurfaceStyle.Solid, effectiveSurfaceStyle(SurfaceStyle.Solid, SurfaceConditions(powerSave = true)))
        assertNull(solidReason(SurfaceStyle.Solid, SurfaceConditions(powerSave = true, highContrast = true)))
    }

    @Test fun frostedWhenNothingStandsInTheWay() {
        assertEquals(SurfaceStyle.Frosted, effectiveSurfaceStyle(SurfaceStyle.Frosted, fine))
        assertNull(solidReason(SurfaceStyle.Frosted, fine))
    }

    @Test fun phoneConditionsTurnFrostedSolid() {
        val cases = mapOf(
            SurfaceConditions(powerSave = true) to SolidReason.BatterySaver,
            SurfaceConditions(highContrast = true) to SolidReason.HighContrast,
            SurfaceConditions(blurSupported = false) to SolidReason.Unsupported,
            // An unsupported device is the reason to show even when Battery Saver is on too.
            SurfaceConditions(powerSave = true, blurSupported = false) to SolidReason.Unsupported,
        )
        for ((c, reason) in cases) {
            assertEquals(c.toString(), reason, solidReason(SurfaceStyle.Frosted, c))
            assertEquals(c.toString(), SurfaceStyle.Solid, effectiveSurfaceStyle(SurfaceStyle.Frosted, c))
        }
    }

    @Test fun contrastRatioMatchesWcag() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.Red, Color.Red), 0.0001)
        assertEquals(4.48, contrastRatio(Color(0xFF777777), Color.White), 0.01)
    }

    /**
     * Text and icons on glass are drawn in onSurface (onSurfaceVariant would need ~82% opacity in
     * dark themes) and keep 4.5:1 over the large flat colours the app puts behind glass: cards,
     * the detail hero, map land, chips. The nav bar holds only icons, so it needs 3:1. Plain
     * `primary` is left out: it only shows as thin arcs and small pills, which the blur averages away.
     */
    @Test fun textOnGlassKeepsContrastOverEveryBackdrop() {
        val schemes = buildList {
            for (dark in listOf(false, true)) {
                for (seed in ThemeSeed.entries - ThemeSeed.Wallpaper) add("$seed dark=$dark" to seedScheme(seed, dark))
                add("Qantas dark=$dark" to AirlineScheme.generate(0xFFE40000.toInt(), dark).colors)
                add("Jetstar dark=$dark" to AirlineScheme.generate(0xFFFF5115.toInt(), dark).colors)
            }
        }
        val failures = buildList {
            for ((name, s) in schemes) for (role in GlassRole.entries) for ((bgName, bg) in backdrops(s)) {
                val ratio = contrastRatio(s.onSurface, glassOver(s.surfaceContainer, role.alpha, bg))
                val need = if (role == GlassRole.Bar) 3.0 else 4.5
                if (ratio < need) add("$name $role over $bgName: %.2f < $need".format(ratio))
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun backdrops(s: ColorScheme) = listOf(
        "surface" to s.surface,
        "surfaceContainerHighest" to s.surfaceContainerHighest,
        "primaryContainer" to s.primaryContainer,
        "secondaryContainer" to s.secondaryContainer,
        "tertiaryContainer" to s.tertiaryContainer,
    )
}
