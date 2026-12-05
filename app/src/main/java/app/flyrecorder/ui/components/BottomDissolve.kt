package app.flyrecorder.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.pow

/**
 * Staggered 6dp halftone dissolve that separates floating bottom chrome from scrolling
 * content without a shadow. Dots grow from 0 to fully covering as they approach the bottom.
 */
@Composable
fun BottomDissolve(
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
    color: Color = MaterialTheme.colorScheme.surface,
    step: Dp = 6.dp,
) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val s = step.toPx()
        // Radius that fully covers a staggered grid cell.
        val maxR = s * 0.72f
        var row = 0
        var y = s / 2f
        while (y < size.height + s) {
            val t = (y / size.height).coerceIn(0f, 1f)
            // Ease in: nothing for the top ~25%, then grow to full coverage.
            val p = ((t - 0.25f) / 0.6f).coerceIn(0f, 1f).pow(1.4f)
            val r = maxR * p
            if (r > 0.2f) {
                var x = if (row % 2 == 0) s / 2f else s
                while (x < size.width + s) {
                    drawCircle(color, r, Offset(x, y))
                    x += s
                }
            }
            y += s * 0.866f
            row++
        }
    }
}
