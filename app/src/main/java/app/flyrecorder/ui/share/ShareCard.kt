package app.flyrecorder.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flyrecorder.R
import app.flyrecorder.data.Airlines
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.StatusBadge
import app.flyrecorder.ui.detail.FlightDetail
import app.flyrecorder.ui.detail.Timing
import app.flyrecorder.ui.home.InfoTile
import app.flyrecorder.ui.home.RouteArc
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes

/**
 * The picture sent by Share (Figma "Share" page, ShareCard). Only what someone meeting or
 * following the traveller needs: no booking reference, seat or notes.
 */
@Composable
fun ShareCard(f: FlightDetail, sharedAt: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val numeric = FlyTheme.numeric
    Column(
        modifier
            .fillMaxWidth()
            .clip(Shapes.Hero)
            .background(c.primaryContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.FlightTakeoff, contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer, modifier = Modifier.weight(1f))
            StatusBadge(f.status)
        }

        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(headline(f), style = MaterialTheme.typography.headlineMedium, color = c.onPrimaryContainer)
            Text(subtitle(f), style = MaterialTheme.typography.bodyLarge, color = c.onPrimaryContainer)
        }

        Column(
            Modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLowest).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AirlineMark(f.airlineIata)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${Airlines.name(f.airlineIata)} ${f.flightCode}",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    f.aircraft?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1) }
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(f.fromIata, style = numeric.large, color = c.onSurface)
                    Text("${f.fromCity} · ${f.departureZone}", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
                    Text(f.departureTime, style = numeric.medium, color = c.primary)
                }
                Column(
                    Modifier.weight(1f).padding(bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RouteArc(Modifier.fillMaxWidth().height(36.dp))
                    Text(formatDuration(f.duration), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(f.toIata, style = numeric.large, color = c.onSurface)
                    Text("${f.toCity} · ${f.arrivalZone}", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
                    Text(f.arrivalTime, style = numeric.medium, color = c.primary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoTile(stringResource(R.string.share_departs), f.departureTerminal, Modifier.weight(1f))
                InfoTile(stringResource(R.string.tile_gate), f.gate, Modifier.weight(1f))
                // Highlighted: where the person picking you up should go.
                InfoTile(
                    stringResource(R.string.share_arrives),
                    f.arrivalTerminal,
                    Modifier.weight(1f),
                    container = c.tertiaryContainer,
                    labelColor = c.onTertiaryContainer,
                    valueColor = c.onTertiaryContainer,
                )
            }
        }

        Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.share_footer, sharedAt), style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer)
        }
    }
}

@Composable
private fun headline(f: FlightDetail): String = when (f.timing) {
    is Timing.Departs, Timing.InAir -> stringResource(R.string.share_headline_upcoming, f.toCity)
    is Timing.Flown -> stringResource(R.string.share_headline_landed, f.toCity)
    is Timing.Cancelled -> stringResource(R.string.share_headline_cancelled, f.toCity)
}

@Composable
private fun subtitle(f: FlightDetail): String = when (f.timing) {
    is Timing.Flown -> stringResource(R.string.share_subtitle_landed, f.dateLabel, f.arrivalTime, f.arrivalZone)
    is Timing.Cancelled -> f.dateLabel
    else -> stringResource(R.string.share_subtitle_landing, f.dateLabel, f.arrivalTime, f.arrivalZone)
}
