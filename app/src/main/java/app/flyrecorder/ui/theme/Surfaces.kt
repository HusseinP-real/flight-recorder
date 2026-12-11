package app.flyrecorder.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** Settings → Appearance → Surfaces (design skill §9). */
enum class SurfaceStyle { Solid, Frosted }

/** What the phone says right now that can turn Frosted back into Solid. */
data class SurfaceConditions(
    val powerSave: Boolean = false,
    /** High-contrast text, or the system contrast set to medium or high. Android has no public "reduce transparency" switch. */
    val highContrast: Boolean = false,
    /** False where Haze knows backdrop blur draws badly. */
    val blurSupported: Boolean = true,
)

/** Why Frosted is drawn solid at the moment, shown under the choice in Appearance. */
enum class SolidReason { BatterySaver, HighContrast, Unsupported }

/** The reason Frosted is being drawn solid, or null when the setting is drawn as chosen. */
fun solidReason(setting: SurfaceStyle, c: SurfaceConditions): SolidReason? = when {
    setting == SurfaceStyle.Solid -> null
    !c.blurSupported -> SolidReason.Unsupported
    c.powerSave -> SolidReason.BatterySaver
    c.highContrast -> SolidReason.HighContrast
    else -> null
}

/** The style to draw: the user's choice, unless the phone asks for solid surfaces. Only the texture changes, never the colours. */
fun effectiveSurfaceStyle(setting: SurfaceStyle, c: SurfaceConditions): SurfaceStyle =
    if (solidReason(setting, c) == null) setting else SurfaceStyle.Solid

/** The surface style in effect for this composition. */
val LocalSurfaceStyle = staticCompositionLocalOf { SurfaceStyle.Solid }

/**
 * Where a piece of glass sits; each has its own tint opacity over `surfaceContainer` (§9).
 * The contrast test (SurfacesTest) checks these against the worst backdrops in every theme.
 */
enum class GlassRole(val alpha: Float) {
    /** Floating nav bar. */
    Bar(0.62f),
    /** Top app bars and the status-bar strip. */
    Top(0.68f),
    /** Bottom sheets and menus. */
    Sheet(0.70f),
}

object Glass {
    val blurRadius = 28.dp
    const val OUTLINE_ALPHA = 0.5f
}

/** WCAG contrast ratio of two opaque colours, 1..21. */
fun contrastRatio(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** The colour of glass tinted [tint] at [alpha] over a fully blurred [backdrop] (a flat area of one colour). */
fun glassOver(tint: Color, alpha: Float, backdrop: Color): Color = tint.copy(alpha = alpha).compositeOver(backdrop)
