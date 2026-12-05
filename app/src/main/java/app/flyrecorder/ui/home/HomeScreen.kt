package app.flyrecorder.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.ui.theme.FlyMotion
import app.flyrecorder.ui.theme.Shapes

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state, onSelectFilter = viewModel::select, onOpenSettings = onOpenSettings)
}

@Composable
fun HomeContent(
    state: HomeUiState,
    onSelectFilter: (HomeFilter) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = top, bottom = 140.dp),
    ) {
        item(key = "appBar") { AppBar(state, onOpenSettings) }
        if (state.loading) return@LazyColumn
        if (!state.hasAnyFlights) {
            item(key = "empty") { EmptyCard() }
            return@LazyColumn
        }
        item(key = "chips") { FilterChips(state.filters, state.selected, onSelectFilter) }

        if (state.upcoming.isNotEmpty()) {
            item(key = "upcomingHeader") {
                SectionHeader(
                    stringResource(R.string.section_upcoming),
                    pluralStringResource(R.plurals.flight_count, state.upcoming.size, state.upcoming.size),
                )
            }
            item(key = "u${state.upcoming.first().id}") {
                UpcomingFlightCard(state.upcoming.first(), Modifier.padding(horizontal = 16.dp).animateItem())
            }
            val rest = state.upcoming.drop(1)
            itemsIndexed(rest, key = { _, f -> "u${f.id}" }) { i, f ->
                FlightRow(
                    flight = f,
                    meta = "${f.airlineName} ${f.flightCode} · ${f.weekdayTime}",
                    shape = Shapes.segmented(i, rest.size),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = if (i == 0) 8.dp else 2.dp)
                        .animateItem(),
                )
            }
            item(key = "upcomingSpacer") { Spacer(Modifier.height(16.dp)) }
        }

        state.history.forEach { section ->
            item(key = "h${section.year}") {
                SectionHeader(
                    stringResource(R.string.section_history_year, section.year),
                    stringResource(
                        R.string.history_meta,
                        pluralStringResource(R.plurals.flight_count, section.flights.size, section.flights.size),
                        formatKm(section.totalKm),
                    ),
                )
            }
            itemsIndexed(section.flights, key = { _, f -> "p${f.id}" }) { i, f ->
                FlightRow(
                    flight = f,
                    meta = listOfNotNull("${f.airlineName} ${f.flightCode}", f.aircraft).joinToString(" · "),
                    shape = Shapes.segmented(i, section.flights.size),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = if (i == 0) 0.dp else 2.dp)
                        .animateItem(),
                )
            }
            item(key = "h${section.year}Spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AppBar(state: HomeUiState, onOpenSettings: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val subtitle = when {
        state.loading -> ""
        !state.hasAnyFlights -> stringResource(R.string.flights_empty_subtitle)
        state.nextTripInDays == null -> stringResource(R.string.next_trip_none)
        state.nextTripInDays == 0L -> stringResource(R.string.next_trip_today)
        state.nextTripInDays == 1L -> stringResource(R.string.next_trip_tomorrow)
        else -> pluralStringResource(R.plurals.next_trip_in_days, state.nextTripInDays.toInt(), state.nextTripInDays.toInt())
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.nav_flights), style = MaterialTheme.typography.headlineLarge, color = c.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        FilledTonalIconButton(
            onClick = onOpenSettings,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = c.surfaceContainerHigh,
                contentColor = c.onSurfaceVariant,
            ),
        ) { Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings)) }
    }
}

@Composable
private fun FilterChips(filters: List<HomeFilter>, selected: HomeFilter, onSelect: (HomeFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(filters, key = { it.toString() }) { filter ->
            val label = when (filter) {
                HomeFilter.All -> stringResource(R.string.filter_all)
                HomeFilter.Upcoming -> stringResource(R.string.filter_upcoming)
                is HomeFilter.Year -> filter.year.toString()
                HomeFilter.International -> stringResource(R.string.filter_international)
                HomeFilter.Domestic -> stringResource(R.string.filter_domestic)
            }
            FilterChip(label, filter == selected) { onSelect(filter) }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surfaceContainerHigh, FlyMotion.fastEffects(), label = "chipBg")
    val fg by animateColorAsState(if (selected) c.onPrimaryContainer else c.onSurfaceVariant, FlyMotion.fastEffects(), label = "chipFg")
    val radius by animateDpAsState(if (selected) 22.dp else 18.dp, FlyMotion.fastSpatial(), label = "chipRadius")
    Box(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = fg)
    }
}

@Composable
private fun SectionHeader(title: String, meta: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyCard() {
    Column(
        Modifier
            .padding(16.dp)
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(20.dp),
    ) {
        Text(stringResource(R.string.flights_empty_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
