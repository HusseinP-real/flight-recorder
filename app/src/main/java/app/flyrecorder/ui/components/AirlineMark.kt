package app.flyrecorder.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import coil3.compose.AsyncImage

/** Compose [Shape] from a graphics-shapes polygon, scaled to the layout bounds. */
class PolygonShape(polygon: RoundedPolygon) : Shape {
    private val unitPath = polygon.normalized().toPath().asComposePath()

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = androidx.compose.ui.graphics.Path().apply { addPath(unitPath) }
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

/** M3 Expressive "Cookie 9-sided" shape, used for airline marks. */
val Cookie9Shape = PolygonShape(
    RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.8f, rounding = CornerRounding(0.5f)),
)

/** Public airline logo CDN (Aviasales): square icon versions of airline logos, 404 if unknown. */
private fun airlineLogoUrl(code: String, px: Int) = "https://pics.avs.io/al_square/$px/$px/${code.uppercase()}.png"

/**
 * Airline mark on a cookie shape: the airline's logo when it can be loaded (cached on disk by Coil),
 * otherwise the IATA code. Pass [showLogo] = false for non-airline marks such as counts.
 */
@Composable
fun AirlineMark(
    code: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    showLogo: Boolean = true,
) {
    var loaded by remember(code) { mutableStateOf(false) }
    var failed by remember(code) { mutableStateOf(false) }
    val px = with(LocalDensity.current) { size.roundToPx() }
    Box(
        modifier = modifier
            .size(size)
            .background(if (loaded) Color.White else container, Cookie9Shape),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) Text(code, style = MaterialTheme.typography.labelLarge, color = content)
        if (showLogo && !failed) {
            AsyncImage(
                model = airlineLogoUrl(code, px),
                contentDescription = null,
                onSuccess = { loaded = true },
                onError = { failed = true },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(Cookie9Shape),
            )
        }
    }
}
