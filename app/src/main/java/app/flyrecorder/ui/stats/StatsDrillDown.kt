package app.flyrecorder.ui.stats

import app.flyrecorder.ui.components.GlassTopBarPage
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.flyrecorder.FlyApplication
import app.flyrecorder.R
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightRepository
import app.flyrecorder.ui.components.ChoiceChip
import app.flyrecorder.ui.distanceUnitLabel
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.formatDistanceNumber
import app.flyrecorder.ui.home.FlightItem
import app.flyrecorder.ui.home.FlightRow
import app.flyrecorder.ui.home.HomeFormats
import app.flyrecorder.ui.home.HomeViewModel
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.home.toItem
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock

// ---------------------------------------------------------------- List

data class StatsListUiState(
    val loading: Boolean = true,
    val year: StatsYear = StatsYear(null),
    val totalFlights: Int = 0,
    val sort: BreakdownSort = BreakdownSort.Flights,
    val rows: List<BreakdownRow> = emptyList(),
)

class StatsListViewModel(repository: FlightRepository, clock: Clock, val kind: StatsKind, year: StatsYear) : ViewModel() {
    private val sort = MutableStateFlow(BreakdownSort.Flights)

    val state: StateFlow<StatsListUiState> = combine(repository.flights, sort) { all, s ->
        val sel = selectFlown(all, year, clock.instant()) { Airports[it] }
        StatsListUiState(false, sel.active, sel.flights.size, s, breakdown(sel.flights, kind, { Airports[it] }, s))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsListUiState())

    fun sortBy(s: BreakdownSort) {
        sort.value = s
    }

    companion object {
        fun factory(kind: StatsKind, year: StatsYear): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                StatsListViewModel(container.flights, container.clock, kind, year)
            }
        }
    }
}

@Composable
fun StatsListScreen(kind: StatsKind, year: StatsYear, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val vm: StatsListViewModel = viewModel(key = "list-$kind-${year.year}", factory = StatsListViewModel.factory(kind, year))
    val state by vm.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val palette = sharePalette()
    GlassTopBarPage(
        topBar = {
            StatsTopBar(
                kindTitle(kind),
                if (state.loading) null else stringResource(
                    R.string.stats_pair, yearLabel(state.year),
                    pluralStringResource(R.plurals.flight_count, state.totalFlights, state.totalFlights),
                ),
                onBack,
            )
        },
    ) { source, inlineTopBar ->
        LazyColumn(
            Modifier.fillMaxSize().then(source).statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 48.dp),
        ) {
            item { inlineTopBar() }
            if (state.loading) return@LazyColumn
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.stats_sort_by), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                    for ((s, label) in listOf(
                        BreakdownSort.Flights to R.string.stats_flights,
                        BreakdownSort.Distance to R.string.stats_sort_distance,
                        BreakdownSort.Time to R.string.stats_sort_time,
                    )) ChoiceChip(stringResource(label), state.sort == s, onClick = { vm.sortBy(s) })
                }
            }
            if (kind == StatsKind.Airlines && state.rows.size > 1) item {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLow).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.stats_share), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    val top = state.rows.sortedByDescending { it.flights }
                    StackedBar(top.take(4).mapIndexed { i, r -> r.flights to palette[i] } + (top.drop(4).sumOf { it.flights } to c.outlineVariant))
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            val max = state.rows.maxOfOrNull { measure(it, state.sort) } ?: 1.0
            itemsIndexed(state.rows, key = { _, r -> r.key }) { i, row ->
                Row(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = if (i == 0) 0.dp else 2.dp)
                        .fillMaxWidth()
                        .clip(Shapes.segmented(i, state.rows.size))
                        .background(c.surfaceContainer)
                        .clickable { onOpen(row.key) }
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                        .animateItem(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ItemMark(kind, row.key)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(itemTitle(kind, row.key, row.label), style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rowMeta(row), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ShareBar((measure(row, state.sort) / max).toFloat(), if (i == 0) c.primary else c.primary.copy(alpha = 0.55f))
                    }
                    Text(
                        when (state.sort) {
                            BreakdownSort.Flights -> percent(row.flights, state.totalFlights)
                            BreakdownSort.Distance -> formatDistanceNumber(row.km)
                            BreakdownSort.Time -> formatDuration(row.inAir)
                        },
                        style = FlyTheme.numeric.small, color = c.onSurface, textAlign = TextAlign.End,
                    )
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun measure(row: BreakdownRow, sort: BreakdownSort): Double = when (sort) {
    BreakdownSort.Flights -> row.flights.toDouble()
    BreakdownSort.Distance -> row.km.toDouble()
    BreakdownSort.Time -> row.inAir.seconds.toDouble()
}.coerceAtLeast(1.0)

// ---------------------------------------------------------------- Detail

data class StatsDetailUiState(
    val loading: Boolean = true,
    val detail: StatsDetail? = null,
    val flights: List<FlightItem> = emptyList(),
)

class StatsDetailViewModel(
    repository: FlightRepository,
    clock: Clock,
    formats: Flow<HomeFormats>,
    kind: StatsKind,
    key: String,
    year: StatsYear,
) : ViewModel() {
    val state: StateFlow<StatsDetailUiState> = combine(repository.flights, formats) { all, f ->
        val d = buildStatsDetail(all, year, kind, key, clock.instant()) { Airports[it] }
        StatsDetailUiState(false, d, d?.flightList?.map { it.toItem(f) } ?: emptyList())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsDetailUiState())

    companion object {
        fun factory(kind: StatsKind, key: String, year: StatsYear): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FlyApplication).container
                val formats = container.settings.prefs.map { it.clock to it.language }.distinctUntilChanged()
                    .map { (clock, lang) -> HomeViewModel.formats(lang.locale(), clock) }
                StatsDetailViewModel(container.flights, container.clock, formats, kind, key, year)
            }
        }
    }
}

/** Flights shown before "Show all". */
private const val FlightPreview = 5

@Composable
fun StatsDetailScreen(
    kind: StatsKind,
    key: String,
    year: StatsYear,
    onBack: () -> Unit,
    onOpenDetail: (StatsKind, String) -> Unit,
    onOpenFlight: (Long) -> Unit,
) {
    val vm: StatsDetailViewModel = viewModel(key = "detail-$kind-$key-${year.year}", factory = StatsDetailViewModel.factory(kind, key, year))
    val state by vm.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    var showAll by rememberSaveable { mutableStateOf(false) }
    val d = state.detail
    GlassTopBarPage(
        topBar = {
            StatsTopBar(
                itemTitle(kind, key, d?.label ?: key),
                listOfNotNull(itemSubtitle(kind, key), yearLabel(d?.year ?: year)).joinToString(" · "),
                onBack,
            )
        },
    ) { source, inlineTopBar ->
        LazyColumn(
            Modifier.fillMaxSize().then(source).statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 48.dp),
        ) {
            item { inlineTopBar() }
            if (state.loading) return@LazyColumn
            if (d == null) {
                item {
                    Text(
                        stringResource(R.string.stats_not_found), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp).fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLow).padding(20.dp),
                    )
                }
                return@LazyColumn
            }
            item { DetailHero(d, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }

            if (d.directions.size > 1 || (kind == StatsKind.Routes && d.directions.isNotEmpty())) item {
                StatsSectionHeader(stringResource(R.string.stats_direction))
                val palette = sharePalette()
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLow).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StackedBar(d.directions.mapIndexed { i, r -> r.flights to palette[i % palette.size] })
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        d.directions.forEachIndexed { i, r ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(palette[i % palette.size]))
                                Text("${r.key.replace("-", " → ")}  ${r.flights}", style = MaterialTheme.typography.labelLarge, color = c.onSurface)
                            }
                        }
                    }
                }
            }

            d.related.forEach { (other, rows) ->
                item(key = "h$other") {
                    StatsSectionHeader(kindTitle(other), meta = if (rows.size > 1) rows.size.toString() else null)
                }
                val max = rows.maxOf { it.flights }.toFloat()
                itemsIndexed(rows, key = { _, r -> "$other/${r.key}" }) { i, r ->
                    Row(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = if (i == 0) 0.dp else 2.dp)
                            .fillMaxWidth()
                            .clip(Shapes.segmented(i, rows.size))
                            .background(c.surfaceContainer)
                            .clickable { onOpenDetail(other, r.key) }
                            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ItemMark(other, r.key, size = 36.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(itemTitle(other, r.key, r.label), style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            ShareBar(r.flights / max, if (i == 0) c.primary else c.primary.copy(alpha = 0.55f))
                        }
                        Text(stringResource(R.string.stats_times, r.flights), style = FlyTheme.numeric.small, color = c.onSurface)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }

            item { StatsSectionHeader(stringResource(R.string.stats_flights), meta = state.flights.size.toString()) }
            val shown = if (showAll) state.flights else state.flights.take(FlightPreview)
            itemsIndexed(shown, key = { _, f -> "f${f.id}" }) { i, f ->
                FlightRow(
                    flight = f,
                    meta = listOfNotNull("${f.airlineName} ${f.flightCode}", f.aircraft).joinToString(" · "),
                    shape = Shapes.segmented(i, shown.size),
                    onClick = { onOpenFlight(f.id) },
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = if (i == 0) 0.dp else 2.dp),
                )
            }
            if (!showAll && state.flights.size > FlightPreview) item {
                FilledTonalButton(
                    onClick = { showAll = true },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.stats_show_all_flights, state.flights.size)) }
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun DetailHero(d: StatsDetail, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val fg = c.onPrimaryContainer
    Column(
        modifier.fillMaxWidth().clip(Shapes.Hero).background(c.primaryContainer).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.clip(CircleShape).background(c.surface).padding(6.dp)) { ItemMark(d.kind, d.key, size = 52.dp) }
            Column(Modifier.weight(1f)) {
                Text(itemTitle(d.kind, d.key, d.label), style = MaterialTheme.typography.headlineSmall, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.stats_rank, d.rank, d.of, percent((d.share * 1000).toInt(), 1000)),
                    style = MaterialTheme.typography.bodyMedium, color = fg,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kpi(d.flights.toString(), stringResource(R.string.stats_flights), fg, Modifier.weight(1f))
            Kpi(formatDistanceNumber(d.km), distanceUnitLabel(), fg, Modifier.weight(1.2f))
            Kpi(formatDuration(d.inAir), stringResource(R.string.stats_in_air), fg, Modifier.weight(1.3f))
        }
    }
}
