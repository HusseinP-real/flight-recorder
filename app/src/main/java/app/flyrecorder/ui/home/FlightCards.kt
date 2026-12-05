package app.flyrecorder.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flyrecorder.R
import app.flyrecorder.ui.distanceUnitLabel
import app.flyrecorder.ui.formatDistanceNumber
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.StatusBadge
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes
import java.text.NumberFormat
import java.time.Duration

@Composable
fun formatDuration(d: Duration): String =
    stringResource(R.string.duration_hm, d.toHours(), d.toMinutesPart())

/** Hero card for the next upcoming flight (Figma FlightCard/Upcoming). */
@Composable
fun UpcomingFlightCard(flight: FlightItem, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val numeric = FlyTheme.numeric
    Column(
        modifier
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(c.surfaceContainerLow)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AirlineMark(flight.airlineIata)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${flight.airlineName} ${flight.flightCode}",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(flight.dateLabel, flight.aircraft).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusBadge(flight.status)
        }

        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(flight.fromIata, style = numeric.large, color = c.onSurface)
                Text(flight.fromPlace, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
                Text(flight.departureTime, style = numeric.medium, color = c.primary)
            }
            Column(
                Modifier.weight(1f).padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RouteArc(Modifier.width(140.dp).height(36.dp))
                Text(formatDuration(flight.duration), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(flight.toIata, style = numeric.large, color = c.onSurface)
                Text(flight.toPlace, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
                Text(flight.arrivalTime, style = numeric.medium, color = c.primary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoTile(stringResource(R.string.tile_terminal), flight.terminal, Modifier.weight(1f))
            InfoTile(stringResource(R.string.tile_gate), flight.gate, Modifier.weight(1f))
            InfoTile(stringResource(R.string.tile_seat), flight.seat, Modifier.weight(1f))
        }
    }
}

/** Dashed great-circle-ish arc between two dots with the plane at the apex. */
@Composable
internal fun RouteArc(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val r = 4.dp.toPx()
            val start = Offset(r, size.height - r)
            val end = Offset(size.width - r, size.height - r)
            // Control point chosen so the curve's apex sits near the top edge.
            val control = Offset(size.width / 2, -size.height * 0.55f)
            val path = Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(control.x, control.y, end.x, end.y)
            }
            drawPath(
                path,
                color = color,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())),
                ),
            )
            drawCircle(color, r, start)
            drawCircle(color, r, end)
        }
        Icon(
            Icons.Rounded.Flight,
            contentDescription = null,
            tint = color,
            modifier = Modifier.align(Alignment.TopCenter).size(20.dp).rotate(90f),
        )
    }
}

@Composable
internal fun InfoTile(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(
        modifier
            .clip(Shapes.Tile)
            .background(container)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
        Text(value ?: "—", style = FlyTheme.numeric.medium, color = valueColor, maxLines = 1)
    }
}

/** Compact flight row (Figma FlightRow/History). [shape] comes from the segmented-list position. */
@Composable
fun FlightRow(flight: FlightItem, meta: String, shape: Shape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.surfaceContainerHighest),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(flight.day, style = FlyTheme.numeric.small, color = c.onSurface)
            Text(flight.month, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(flight.fromIata, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = c.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(flight.toIata, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            }
            Text(meta, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatDistanceNumber(flight.distanceKm.toLong()), style = FlyTheme.numeric.small, color = c.onSurface)
            Text(distanceUnitLabel(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}
