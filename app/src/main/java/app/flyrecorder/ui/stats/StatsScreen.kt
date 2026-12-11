package app.flyrecorder.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.ChoiceChip
import app.flyrecorder.ui.distanceUnitLabel
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.formatDistanceNumber
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes
import java.text.NumberFormat
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(
    onOpenList: (StatsKind, StatsYear) -> Unit,
    onOpenDetail: (StatsKind, String, StatsYear) -> Unit,
    onOpenFlight: (Long) -> Unit,
    onOpenReview: (Int) -> Unit = {},
    viewModel: StatsViewModel = viewModel(factory = StatsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StatsContent(
        state,
        viewModel::select,
        onOpenList = { onOpenList(it, state.selected) },
        onOpenDetail = { kind, key -> onOpenDetail(kind, key, state.selected) },
        onOpenFlight = onOpenFlight,
        onOpenReview = onOpenReview,
    )
}

@Composable
fun StatsContent(
    state: StatsUiState,
    onSelect: (StatsYear) -> Unit,
    onOpenList: (StatsKind) -> Unit = {},
    onOpenDetail: (StatsKind, String) -> Unit = { _, _ -> },
    onOpenFlight: (Long) -> Unit = {},
    onOpenReview: (Int) -> Unit = {},
) {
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
                ChoiceChip(yearLabel(y), y == state.selected, onClick = { onSelect(y) })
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

        state.selected.year?.let { year ->
            ReviewBanner(year, state, { onOpenReview(year) }, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp))
        }

        Hero(state, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

        StatsSectionHeader(stringResource(R.string.stats_explore))
        Explore(state, onOpenList, Modifier.padding(horizontal = 16.dp))

        if (state.topRoutes.isNotEmpty()) {
            StatsSectionHeader(stringResource(R.string.stats_top_routes), onSeeAll = { onOpenList(StatsKind.Routes) })
            TopRoutes(state.topRoutes, { onOpenDetail(StatsKind.Routes, it) }, Modifier.padding(horizontal = 16.dp))
        }

        if (state.topAirlines.isNotEmpty()) {
            StatsSectionHeader(stringResource(R.string.stats_airlines), onSeeAll = { onOpenList(StatsKind.Airlines) })
            AirlineShare(state, { onOpenDetail(StatsKind.Airlines, it) }, Modifier.padding(horizontal = 16.dp))
        }

        StatsSectionHeader(stringResource(R.string.stats_records))
        Records(state, onOpenFlight, Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun Hero(state: StatsUiState, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val fg = c.onPrimaryContainer
    Box(modifier.fillMaxWidth().clip(Shapes.Hero).background(c.primaryContainer)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.stats_distance).uppercase(), style = MaterialTheme.typography.labelMedium, color = fg)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(formatDistanceNumber(state.km), style = FlyTheme.numeric.hero, color = fg, modifier = Modifier.alignByBaseline())
                    Text(distanceUnitLabel(), style = MaterialTheme.typography.titleLarge, color = fg, modifier = Modifier.alignByBaseline())
                }
                Row(
                    Modifier.clip(CircleShape).background(c.surface.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.stats_around_earth_short, "%.2f".format(state.aroundEarth)), style = MaterialTheme.typography.labelLarge, color = fg)
                }
            }
            HorizontalDivider(color = fg.copy(alpha = 0.15f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val n = NumberFormat.getIntegerInstance()
                Kpi(n.format(state.flights), stringResource(R.string.stats_flights), fg, Modifier.weight(1f))
                Kpi(formatDuration(state.inAir), stringResource(R.string.stats_in_air), fg, Modifier.weight(1.3f))
                Kpi(n.format(state.countries), stringResource(R.string.stats_countries), fg, Modifier.weight(1f))
            }
            Chart(state)
        }
    }
}

@Composable
private fun Chart(state: StatsUiState) {
    val c = MaterialTheme.colorScheme
    val fg = c.onPrimaryContainer
    val byMonth = state.selected.year != null
    val locale = Locale.getDefault()
    fun label(bar: ChartBar) = if (byMonth) Month.of(bar.label).getDisplayName(TextStyle.NARROW_STANDALONE, locale) else "’" + (bar.label % 100).toString().padStart(2, '0')
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(
                stringResource(if (byMonth) R.string.stats_flights_by_month else R.string.stats_flights_by_year),
                style = MaterialTheme.typography.labelMedium, color = fg, modifier = Modifier.weight(1f),
            )
            state.busiest?.let { b ->
                val name = if (b.month != null) Month.of(b.month).getDisplayName(TextStyle.SHORT_STANDALONE, locale) else b.year.toString()
                Text(stringResource(R.string.stats_busiest_short, name), style = MaterialTheme.typography.labelMedium, color = fg)
            }
        }
        val max = state.chart.maxOf { it.flights }.coerceAtLeast(1)
        val busiest = state.busiest?.let { it.month ?: it.year }
        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            state.chart.forEach { bar ->
                val alpha = when {
                    bar.flights == 0 -> 0.15f
                    bar.label == busiest -> 1f
                    else -> 0.45f
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(if (bar.flights == 0) 4.dp else 8.dp + 48.dp * bar.flights / max)
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.primary.copy(alpha = alpha)),
                )
            }
        }
        // Too many years to label every bar: label every other one.
        val every = if (state.chart.size > 12) 2 else 1
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.chart.forEachIndexed { i, bar ->
                Text(
                    if (i % every == 0) label(bar) else "",
                    style = MaterialTheme.typography.labelSmall, color = fg, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Explore(state: StatsUiState, onOpen: (StatsKind) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val n = NumberFormat.getIntegerInstance()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExploreTile(StatsKind.Airports, n.format(state.airports), stringResource(R.string.stats_airports), onOpen, Modifier.weight(1f)) {
                val more = state.airports - state.topAirports.size.coerceAtMost(3)
                Text(
                    state.topAirports.take(3).joinToString(" · ") { it.label } + if (more > 0) "  " + stringResource(R.string.stats_more, more) else "",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            ExploreTile(StatsKind.Airlines, n.format(state.airlines), stringResource(R.string.stats_airlines), onOpen, Modifier.weight(1f)) {
                Row {
                    state.topAirlines.forEachIndexed { i, a ->
                        AirlineMark(a.label, size = 28.dp, modifier = Modifier.offset(x = (-6 * i).dp))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExploreTile(StatsKind.Countries, n.format(state.countries), stringResource(R.string.stats_countries), onOpen, Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    state.topCountries.take(3).forEach {
                        Text(
                            it.label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    val more = state.countries - 3
                    if (more > 0) Text(stringResource(R.string.stats_more, more), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                }
            }
            ExploreTile(StatsKind.Aircraft, n.format(state.aircraftTypes), stringResource(R.string.stats_aircraft_types), onOpen, Modifier.weight(1f)) {
                state.topAircraft.firstOrNull()?.let {
                    Text(stringResource(R.string.stats_mostly, it.label), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ExploreTile(
    kind: StatsKind,
    value: String,
    label: String,
    onOpen: (StatsKind) -> Unit,
    modifier: Modifier,
    preview: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(Shapes.Card)
            .background(c.surfaceContainerLow)
            .clickable { onOpen(kind) }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(kindIcon(kind), contentDescription = null, tint = c.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Column {
            Text(value, style = FlyTheme.numeric.large, color = c.onSurface, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, maxLines = 1)
        }
        Box(Modifier.height(28.dp), contentAlignment = Alignment.CenterStart) { preview() }
    }
}

@Composable
private fun TopRoutes(routes: List<RouteRank>, onOpen: (String) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val max = routes.maxOf { it.flights }.toFloat()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        routes.forEachIndexed { i, r ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Shapes.segmented(i, routes.size))
                    .background(c.surfaceContainer)
                    .clickable { onOpen(r.key) }
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (i == 0) c.primary else c.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) { Text((i + 1).toString(), style = MaterialTheme.typography.labelLarge, color = if (i == 0) c.onPrimary else c.onSurfaceVariant) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(r.a, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                        Icon(Icons.Rounded.SyncAlt, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Text(r.b, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                    }
                    ShareBar(r.flights / max, if (i == 0) c.primary else c.primary.copy(alpha = 0.55f))
                    Text(stringResource(R.string.stats_each_way, formatDistance(r.km)), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(r.flights.toString(), style = FlyTheme.numeric.small, color = c.onSurface)
                    Text(stringResource(R.string.stats_flights), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun AirlineShare(state: StatsUiState, onOpen: (String) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val palette = sharePalette()
    val shown = state.topAirlines
    val other = state.flights - shown.sumOf { it.count }
    Column(
        modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLow).padding(top = 20.dp, bottom = 8.dp),
    ) {
        StackedBar(
            shown.mapIndexed { i, a -> a.count to palette[i % palette.size] } + (other to c.outlineVariant),
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        shown.forEachIndexed { i, a ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(a.label) }.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AirlineMark(a.label, size = 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(itemTitle(StatsKind.Airlines, a.label), style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pluralStringResource(R.plurals.flight_count, a.count, a.count), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Box(Modifier.size(10.dp).clip(CircleShape).background(palette[i % palette.size]))
                Text(percent(a.count, state.flights), style = FlyTheme.numeric.small, color = c.onSurface, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
            }
        }
    }
}

fun percent(part: Int, total: Int): String = if (total == 0) "0%" else "${Math.round(part * 100.0 / total)}%"

@Composable
private fun Records(state: StatsUiState, onOpenFlight: (Long) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.longest?.let { r ->
                RecordCard(
                    Icons.Rounded.NorthEast, stringResource(R.string.stats_longest), formatDistance(r.km),
                    "${r.fromIata} → ${r.toIata} · ${formatDuration(r.duration)}",
                    c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f),
                ) { onOpenFlight(r.id) }
            }
            state.shortest?.let { r ->
                RecordCard(
                    Icons.Rounded.SouthWest, stringResource(R.string.stats_shortest), formatDistance(r.km),
                    "${r.fromIata} → ${r.toIata} · ${formatDuration(r.duration)}",
                    c.surfaceContainerLow, c.onSurface, Modifier.weight(1f),
                ) { onOpenFlight(r.id) }
            } ?: Spacer(Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.busiest?.let { b ->
                RecordCard(
                    Icons.Rounded.Event,
                    stringResource(if (b.month != null) R.string.stats_busiest_month else R.string.stats_busiest_year),
                    if (b.month != null) Month.of(b.month).getDisplayName(TextStyle.FULL_STANDALONE, locale) else b.year.toString(),
                    stringResource(R.string.stats_pair, pluralStringResource(R.plurals.flight_count, b.flights, b.flights), formatDistance(b.km)),
                    c.surfaceContainerLow, c.onSurface, Modifier.weight(1f), null,
                )
            }
            RecordCard(
                Icons.Rounded.Schedule, stringResource(R.string.stats_average), formatDuration(state.averageTime),
                stringResource(R.string.stats_average_meta, formatDistance(state.averageKm)),
                c.surfaceContainerLow, c.onSurface, Modifier.weight(1f), null,
            )
        }
    }
}

@Composable
private fun RecordCard(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    bg: Color,
    fg: Color,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    Column(
        modifier
            .clip(Shapes.Card)
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(value, style = MaterialTheme.typography.titleLarge, color = fg, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Entry to the year in review, shown for a year chip. */
@Composable
private fun ReviewBanner(year: Int, state: StatsUiState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(c.primary)
            .clickable(onClick = onOpen)
            .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.review_banner_label).uppercase(), style = MaterialTheme.typography.labelSmall, color = c.tertiaryContainer)
            Text(stringResource(R.string.review_banner_title, year), style = MaterialTheme.typography.titleLarge, color = c.onPrimary)
            Text(
                pluralStringResource(R.plurals.review_n_flights, state.flights, state.flights) + " · " + formatDistance(state.km),
                style = MaterialTheme.typography.bodySmall,
                color = c.onPrimary.copy(alpha = 0.8f),
            )
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(c.onPrimary), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.review_banner_label), tint = c.primary)
        }
    }
}
