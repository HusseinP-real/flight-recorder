package app.flyrecorder.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.flyrecorder.ui.theme.Glass
import app.flyrecorder.ui.theme.GlassRole
import app.flyrecorder.ui.theme.LocalSurfaceStyle
import app.flyrecorder.ui.theme.SurfaceStyle
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** The app root's blur source (the NavHost), for chrome drawn outside it: the nav bar and the status-bar strip. */
val LocalRootHaze = staticCompositionLocalOf<HazeState?> { null }

/** True inside glass chrome: secondary text and icons switch to onSurface to keep 4.5:1 (see SurfacesTest). */
val LocalOnGlass = compositionLocalOf { false }

/** Colour for secondary text and icons on floating chrome: onSurfaceVariant on solid, onSurface on glass. */
@Composable
@ReadOnlyComposable
fun chromeVariantColor(): Color =
    if (LocalOnGlass.current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant

/** Whether floating chrome is frosted right now. */
@Composable
@ReadOnlyComposable
fun isFrosted(): Boolean = LocalSurfaceStyle.current == SurfaceStyle.Frosted

/** Bottom-rounded edge of a pinned glass top bar (§9). */
val TopChromeShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

/**
 * Background for floating chrome (bars, sheets, menus). Solid: [solid] in [shape]. Frosted: a 28dp
 * blur of [haze]'s sources behind a `surfaceContainer` tint at the [role]'s opacity, with a 1dp
 * outlineVariant edge and no shadow (design skill §9). Colours come from the current scheme, so
 * airline colours show through the glass too.
 */
@Composable
fun Modifier.chrome(
    role: GlassRole,
    shape: Shape,
    solid: Color,
    haze: HazeState?,
    outline: Boolean = true,
    mask: Brush? = null,
): Modifier {
    if (!isFrosted() || haze == null) return clip(shape).background(solid)
    val c = MaterialTheme.colorScheme
    val tint = c.surfaceContainer.copy(alpha = role.alpha)
    val behind = c.surface
    val fallback = c.surfaceContainer
    val style = remember(tint, behind, fallback, mask) {
        HazeBlurStyle {
            blurRadius(Glass.blurRadius)
            noiseFactor(0f)
            backgroundColor(behind)
            colorEffects(listOf(HazeColorEffect.tint(tint)))
            fallbackColorEffect(HazeColorEffect.tint(fallback))
            mask(mask)
        }
    }
    // Half-resolution input: invisible under a 28dp blur, and much cheaper while the map pans.
    val glass = clip(shape).hazeBlur(HazeInput.Sources(haze), style, performanceMode = HazePerformanceMode.Performance)
    return if (outline) glass.border(1.dp, c.outlineVariant.copy(alpha = Glass.OUTLINE_ALPHA), shape) else glass
}

/**
 * A page with a top bar. Solid: the bar scrolls with the content, as it always has. Frosted: the
 * bar is pinned as glass over the status bar and the content scrolls under it.
 *
 * [content] puts `sourceModifier` on its scrolling container (the blur source) and calls
 * `inlineTopBar` where the bar sits at the top of the content: the real bar when Solid, an
 * invisible stand-in when Frosted so the layout is the same in both.
 */
@Composable
fun GlassTopBarPage(
    topBar: @Composable () -> Unit,
    content: @Composable (sourceModifier: Modifier, inlineTopBar: @Composable () -> Unit) -> Unit,
) {
    val frosted = isFrosted()
    val haze = rememberHazeState()
    Box(Modifier.fillMaxSize()) {
        content(if (frosted) Modifier.hazeSource(haze) else Modifier) {
            if (frosted) {
                Box(Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}) { topBar() }
            } else {
                topBar()
            }
        }
        if (frosted) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .chrome(GlassRole.Top, TopChromeShape, MaterialTheme.colorScheme.surface, haze, outline = false)
                    .statusBarsPadding(),
            ) {
                CompositionLocalProvider(LocalOnGlass provides true) { topBar() }
            }
        }
    }
}

/** Glass behind the status bar for pages without their own top chrome; fades out at its lower edge like the solid scrim. */
@Composable
fun StatusBarGlass(haze: HazeState, modifier: Modifier) {
    val mask = remember { Brush.verticalGradient(0.6f to Color.Black, 1f to Color.Transparent) }
    Box(modifier.chrome(GlassRole.Top, RectangleShape, Color.Transparent, haze, outline = false, mask = mask))
}

/** Marks [haze]'s source when it is non-null. */
fun Modifier.hazeSourceOrNot(haze: HazeState?): Modifier = if (haze == null) this else hazeSource(haze)
