package app.flyrecorder.ui.importer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.importer.FlightyImport
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.PrimaryButton
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun ImportScreen(onBack: () -> Unit, onDone: () -> Unit, vm: ImportViewModel = viewModel(factory = ImportViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::read) }
    val pick = { picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")) }
    val back = {
        if (state is ImportUiState.Preview || state is ImportUiState.NotFlighty || state is ImportUiState.Unreadable) vm.reset() else onBack()
    }
    BackHandler(enabled = state !is ImportUiState.Idle && state !is ImportUiState.Done) { back() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(
                onClick = back,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back)) }
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.import_flighty_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val s = state) {
                ImportUiState.Idle -> Intro(onPick = pick)
                ImportUiState.Reading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is ImportUiState.Preview -> Preview(s, onImport = vm::import)
                is ImportUiState.NotFlighty -> Message(
                    Icons.Rounded.ErrorOutline,
                    stringResource(R.string.import_not_flighty),
                    stringResource(R.string.import_missing_columns, s.missingColumns.joinToString(", ")),
                    stringResource(R.string.import_choose_another) to pick,
                )
                ImportUiState.Unreadable -> Message(
                    Icons.Rounded.ErrorOutline,
                    stringResource(R.string.import_unreadable),
                    null,
                    stringResource(R.string.import_choose_another) to pick,
                )
                is ImportUiState.Done -> Message(
                    Icons.Rounded.CheckCircle,
                    pluralStringResource(R.plurals.import_done, s.count, s.count),
                    null,
                    stringResource(R.string.import_view_flights) to onDone,
                )
            }
        }
    }
}

@Composable
private fun Intro(onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLow).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.import_how_title), style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            listOf(R.string.import_step_1, R.string.import_step_2, R.string.import_step_3).forEachIndexed { i, res ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = c.onPrimaryContainer)
                    }
                    Text(stringResource(res), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.import_privacy), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.weight(1f))
        PrimaryButton(stringResource(R.string.import_choose_file), onPick, icon = Icons.Rounded.FileOpen)
    }
}

@Composable
private fun Preview(s: ImportUiState.Preview, onImport: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(s.fresh.size, stringResource(R.string.import_stat_new), Modifier.weight(1f), highlight = true)
                    Stat(s.duplicates, stringResource(R.string.import_stat_duplicates), Modifier.weight(1f))
                    Stat(s.skipped.size, stringResource(R.string.import_stat_skipped), Modifier.weight(1f))
                }
                if (s.fileName != null) {
                    Text(s.fileName, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (s.skipped.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.import_skipped_header), top = 16.dp) }
                itemsIndexed(s.skipped.take(50)) { i, sk ->
                    Text(
                        stringResource(R.string.import_skipped_line, sk.line, skipReason(sk.reason), sk.detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 1.dp)
                            .clip(Shapes.segmented(i, minOf(s.skipped.size, 50))).background(c.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
            if (s.fresh.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.import_new_header), meta = s.fresh.size.toString(), top = 16.dp) }
                itemsIndexed(s.fresh, key = { i, _ -> i }) { i, f -> FlightLine(f, dateFormat, Shapes.segmented(i, s.fresh.size)) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
        PrimaryButton(
            text = if (s.fresh.isEmpty()) stringResource(R.string.import_nothing_new)
            else pluralStringResource(R.plurals.import_action, s.fresh.size, s.fresh.size),
            onClick = onImport,
            enabled = s.fresh.isNotEmpty() && !s.importing,
            icon = Icons.Rounded.Download,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun Stat(value: Int, label: String, modifier: Modifier, highlight: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.clip(Shapes.Tile).background(if (highlight) c.primaryContainer else c.surfaceContainer).padding(14.dp),
    ) {
        Text(value.toString(), style = FlyTheme.numeric.large, color = if (highlight) c.onPrimaryContainer else c.onSurface)
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (highlight) c.onPrimaryContainer else c.onSurfaceVariant)
    }
}

@Composable
private fun FlightLine(f: FlightEntity, dateFormat: DateTimeFormatter, shape: androidx.compose.ui.graphics.Shape) {
    val c = MaterialTheme.colorScheme
    val zone = Airports[f.fromIata]?.zone ?: ZoneId.systemDefault()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 1.dp).clip(shape).background(c.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AirlineMark(f.airlineIata, size = 36.dp)
        Column(Modifier.weight(1f)) {
            Text("${f.fromIata} → ${f.toIata}", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text(
                "${f.flightCode} · ${f.departureScheduled.atZone(zone).toLocalDate().format(dateFormat)}",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Message(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String?, action: Pair<String, () -> Unit>) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Icon(icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.onSurface)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(action.first, action.second)
    }
}

@Composable
private fun skipReason(reason: FlightyImport.SkipReason): String = stringResource(
    when (reason) {
        FlightyImport.SkipReason.UnknownAirport -> R.string.import_reason_airport
        FlightyImport.SkipReason.UnknownAirline -> R.string.import_reason_airline
        FlightyImport.SkipReason.MissingTime -> R.string.import_reason_time
        FlightyImport.SkipReason.Incomplete -> R.string.import_reason_incomplete
    },
)
