package app.flyrecorder.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AirplaneTicket
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.ui.components.ChoiceChip
import app.flyrecorder.ui.distanceUnitLabel
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.formatDistanceNumber
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes
import java.text.NumberFormat

@Composable
fun StatsScreen(viewModel: StatsViewModel = viewModel(factory = StatsViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StatsContent(state, viewModel::select)
}

@Composable
fun StatsContent(state: StatsUiState, onSelect: (StatsYear) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = 140.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Text(stringResource(R.string.nav_stats), style = MaterialTheme.typography.headlineLarge, color = c.onSurface)
            Text(stringResource(R.string.stats_subtitle), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        if (state.loading) return@Column

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.years, key = { it.year ?: 0 }) { y ->
                ChoiceChip(y.year?.toString() ?: stringResource(R.string.stats_all_time), y == state.selected, onClick = { onSelect(y) })
            }
        }

        if (state.flights == 0) {
            Text(
                stringResource(R.string.stats_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = c.onSurfaceVariant,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .clip(Shapes.Card)
                    .background(c.surfaceContainerLow)
                    .padding(20.dp),
            )
            return@Column
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.height(4.dp))
            DistanceHero(state.km, state.aroundEarth)
            val n = NumberFormat.getIntegerInstance()
            TileRow(
                Tile(Icons.Rounded.FlightTakeoff, n.format(state.flights), stringResource(R.string.stats_flights)),
                Tile(Icons.Rounded.Schedule, formatDuration(state.inAir), stringResource(R.string.stats_in_air)),
            )
            TileRow(
                Tile(Icons.Rounded.Place, n.format(state.airports), stringResource(R.string.stats_airports)),
                Tile(Icons.Rounded.AirplaneTicket, n.format(state.airlines), stringResource(R.string.stats_airlines)),
            )
            TileRow(
                Tile(Icons.Rounded.Flag, n.format(state.countries), stringResource(R.string.stats_countries)),
                Tile(Icons.Rounded.Flight, n.format(state.aircraftTypes), stringResource(R.string.stats_aircraft_types)),
            )
        }

        RankedSection(R.string.stats_top_routes, state.topRoutes, top = 24.dp)
        if (state.topAirlines.isNotEmpty()) {
            SectionHeader(stringResource(R.string.stats_airlines), top = 24.dp)
            AirlineColumns(state.topAirlines, Modifier.padding(horizontal = 16.dp))
        }
        RankedSection(R.string.stats_top_airports, state.topAirports, top = 24.dp)
        RankedSection(R.string.stats_top_aircraft, state.topAircraft, top = 24.dp)

        if (state.longest != null) {
            SectionHeader(stringResource(R.string.stats_records), top = 24.dp)
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val status = FlyTheme.status
                RecordCard(
                    Icons.AutoMirrored.Rounded.CallMade, R.string.stats_longest, state.longest,
                    status.onTimeContainer, status.onTimeOnContainer, Modifier.weight(1f),
                )
                state.shortest?.let {
                    RecordCard(
                        Icons.AutoMirrored.Rounded.CallReceived, R.string.stats_shortest, it,
                        c.surfaceContainerHigh, c.onSurface, Modifier.weight(1f),
                    )
                } ?: Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DistanceHero(km: Long, aroundEarth: Double) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(Shapes.Hero)
            .background(c.primaryContainer),
    ) {
        // Organic decoration in the corner, as in Figma.
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 40.dp, y = 50.dp)
                .size(170.dp)
                .clip(RoundedCornerShape(topStart = 90.dp, topEnd = 60.dp, bottomStart = 70.dp, bottomEnd = 80.dp))
                .background(c.primary.copy(alpha = 0.12f)),
        )
        Icon(
            Icons.Rounded.Public, contentDescription = null, tint = c.onPrimaryContainer,
            modifier = Modifier.align(Alignment.TopEnd).padding(20.dp).size(44.dp),
        )
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 28.dp)) {
            Text(
                stringResource(R.string.stats_distance).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = c.onPrimaryContainer,
            )
            Text(formatDistanceNumber(km), style = FlyTheme.numeric.hero, color = c.onPrimaryContainer)
            Text(
                stringResource(R.string.stats_around_earth, distanceUnitLabel(), "%.2f".format(aroundEarth)),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onPrimaryContainer,
            )
        }
    }
}

private data class Tile(val icon: ImageVector, val value: String, val label: String)

@Composable
private fun TileRow(a: Tile, b: Tile) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(a, Modifier.weight(1f))
        StatTile(b, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(tile: Tile, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(Shapes.Card)
            .background(c.surfaceContainerLow)
            .padding(16.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(tile.icon, contentDescription = null, tint = c.onTertiaryContainer, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(tile.value, style = FlyTheme.numeric.large, color = c.onSurface, maxLines = 1)
        Text(tile.label, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun RankedSection(title: Int, items: List<Ranked>, top: androidx.compose.ui.unit.Dp) {
    if (items.isEmpty()) return
    SectionHeader(stringResource(title), meta = stringResource(R.string.stats_by_flights), top = top)
    val c = MaterialTheme.colorScheme
    val max = items.maxOf { it.count }.toFloat()
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, item ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(Shapes.segmented(i, items.size))
                    .background(c.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.label, style = MaterialTheme.typography.titleMedium, color = c.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Text(
                        pluralStringResource(R.plurals.flight_count, item.count, item.count),
                        style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant,
                    )
                }
                val fraction by animateFloatAsState(item.count / max, label = "bar")
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.15f))) {
                    Box(
                        Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape)
                            .background(if (i == 0) c.primary else c.primary.copy(alpha = 0.55f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun AirlineColumns(items: List<Ranked>, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val palette = listOf(c.primary to c.onPrimary, c.tertiary to c.onTertiary, c.secondary to c.onSecondary, c.outline to c.surface)
    val max = items.maxOf { it.count }.toFloat()
    Row(
        modifier.fillMaxWidth().height(190.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items.forEachIndexed { i, item ->
            val (bg, fg) = palette[i % palette.size]
            val fraction by animateFloatAsState(item.count / max, label = "column")
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.count.toString(), style = FlyTheme.numeric.medium, color = c.onSurface)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((36 + 114 * fraction).dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(bg),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Text(item.label, style = MaterialTheme.typography.labelLarge, color = fg, modifier = Modifier.padding(bottom = 10.dp))
                }
            }
        }
        // Keep four slots so one or two airlines don't stretch into a wall.
        repeat(4 - items.size.coerceAtMost(4)) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun RecordCard(icon: ImageVector, label: Int, record: RecordFlight, bg: Color, fg: Color, modifier: Modifier) {
    Column(
        modifier
            .clip(Shapes.Card)
            .background(bg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(stringResource(label).uppercase(), style = MaterialTheme.typography.labelMedium, color = fg)
        }
        Text(formatDistance(record.km), style = FlyTheme.numeric.medium, color = fg)
        Text("${record.fromIata} → ${record.toIata}", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f))
    }
}
