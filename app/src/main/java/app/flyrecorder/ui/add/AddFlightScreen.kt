@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.flyrecorder.ui.add

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.FlightLand
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airport
import app.flyrecorder.data.Airports
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.TripPurpose
import app.flyrecorder.ui.components.ChoiceChip
import app.flyrecorder.ui.components.FieldTile
import app.flyrecorder.ui.components.FlyTextField
import app.flyrecorder.ui.components.PrimaryButton
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.theme.Shapes
import app.flyrecorder.ui.components.TimeDigitsTransformation
import app.flyrecorder.ui.detail.SeatPosition
import app.flyrecorder.ui.detail.seatPosition
import app.flyrecorder.ui.home.HomeViewModel
import app.flyrecorder.ui.home.UpcomingFlightCard
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.home.toItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AddFlightScreen(
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
    onCommitDraft: ((FlightDraft) -> Unit)? = null,
    onScanBoardingPass: (() -> Unit)? = null,
    onPickedScreenshot: ((Uri) -> Unit)? = null,
    viewModel: AddFlightViewModel = viewModel(factory = AddFlightViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.saved.collect(onSaved) }
    LaunchedEffect(viewModel, onCommitDraft) {
        if (onCommitDraft != null) viewModel.committedDraft.collect(onCommitDraft)
    }
    BackHandler { if (!viewModel.back()) onClose() }

    val title = when {
        state.editing -> R.string.edit_flight
        else -> when (state.step) {
        AddStep.Search -> R.string.add_flight
        AddStep.Manual -> R.string.add_manually
        AddStep.Details -> R.string.flight_details
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val isFirst = state.step == AddStep.Search || (state.editing && state.step == AddStep.Manual)
            FilledTonalIconButton(
                onClick = { if (!viewModel.back()) onClose() },
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    if (isFirst) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(if (isFirst) R.string.close else R.string.back),
                )
            }
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        if (!state.loaded) return@Column
        when (state.step) {
            AddStep.Search -> {
                val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
                SearchStep(
                    draft = state.draft,
                    edit = viewModel::edit,
                    today = viewModel.today(),
                    suggestions = suggestions,
                    onSuggestion = viewModel::useSuggestion,
                    onContinue = viewModel::continueFromSearch,
                    onManual = { viewModel.goTo(AddStep.Manual) },
                    lookup = state.lookup,
                    lookupAvailable = viewModel.lookupAvailable,
                    onLeg = viewModel::useLeg,
                    onScanBoardingPass = onScanBoardingPass,
                    onPickedScreenshot = onPickedScreenshot,
                )
            }
            AddStep.Manual -> ManualStep(state, viewModel::edit, viewModel::continueFromManual)
            AddStep.Details -> DetailsStep(state, viewModel::edit, viewModel::save)
        }
    }
}

@Composable
private fun ColumnScope.StepBody(bottom: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
    if (bottom != null) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { bottom() }
    }
}

// region Search

@Composable
private fun ColumnScope.SearchStep(
    draft: FlightDraft,
    edit: ((FlightDraft) -> FlightDraft) -> Unit,
    today: LocalDate,
    suggestions: List<RouteSuggestion>,
    onSuggestion: (RouteSuggestion) -> Unit,
    onContinue: () -> Unit,
    onManual: () -> Unit,
    lookup: LookupUi,
    lookupAvailable: Boolean,
    onLeg: (Int) -> Unit,
    onScanBoardingPass: (() -> Unit)? = null,
    onPickedScreenshot: ((Uri) -> Unit)? = null,
) {
    var picking by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickedScreenshot?.invoke(uri)
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (draft.flightNumber.isEmpty()) focusRequester.requestFocus() }
    val code = parseFlightCode(draft.flightNumber)
    val c = MaterialTheme.colorScheme
    StepBody(
        bottom = {
            val searching = lookup == LookupUi.Loading
            val willLookUp = lookupAvailable && lookup == LookupUi.Idle
            PrimaryButton(
                text = when {
                    searching -> stringResource(R.string.lookup_searching)
                    code == null -> stringResource(R.string.continue_)
                    willLookUp -> stringResource(R.string.lookup_find, code.airline + code.number)
                    else -> stringResource(R.string.continue_with, code.airline + code.number)
                },
                onClick = onContinue,
                enabled = code != null && !searching,
                icon = if (willLookUp) Icons.Rounded.Search else Icons.AutoMirrored.Rounded.ArrowForward,
            )
        },
    ) {
        Text(
            stringResource(R.string.add_flight_prompt),
            style = MaterialTheme.typography.headlineMedium,
            color = c.onSurface,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        )
        FlyTextField(
            value = draft.flightNumber,
            onValueChange = { v -> edit { it.copy(flightNumber = v.take(8)) } },
            label = stringResource(R.string.field_flight_number),
            icon = Icons.Rounded.Flight,
            placeholder = "QF401",
            allCaps = true,
            modifier = Modifier.focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onContinue() }),
        )
        if (code != null) {
            Text(
                Airlines.name(code.airline),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp),
            )
        }
        if (onPickedScreenshot != null) {
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Settings → Import from pictures → Boarding pass scanner can hide the camera entry.
                if (onScanBoardingPass != null && LocalPrefs.current.boardingPassScanner) ImportEntryTile(
                    icon = Icons.Rounded.QrCodeScanner,
                    title = stringResource(R.string.import_tile_boarding_pass),
                    subtitle = stringResource(R.string.import_tile_boarding_pass_sub),
                    onClick = onScanBoardingPass,
                    modifier = Modifier.weight(1f),
                )
                ImportEntryTile(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    title = stringResource(R.string.import_tile_screenshot),
                    subtitle = stringResource(R.string.import_tile_screenshot_sub),
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                Modifier.padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Text(
                    app.flyrecorder.ui.settings.privacyNoteText(LocalPrefs.current.onlineAi, settings = false),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
        }
        Text(
            stringResource(R.string.field_date),
            style = MaterialTheme.typography.labelLarge,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
        val date = draft.date ?: today
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(stringResource(R.string.today), date == today, onClick = { edit { it.copy(date = today) } })
            ChoiceChip(stringResource(R.string.tomorrow), date == today.plusDays(1), onClick = { edit { it.copy(date = today.plusDays(1)) } })
            if (date != today && date != today.plusDays(1)) {
                ChoiceChip(mediumDate(date), true, onClick = { picking = true })
            }
            FilledTonalIconButton(
                onClick = { picking = true },
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = c.surfaceContainerHigh,
                    contentColor = c.onSurfaceVariant,
                ),
            ) { Icon(Icons.Rounded.CalendarMonth, contentDescription = stringResource(R.string.pick_date)) }
        }
        if (lookup is LookupUi.Choose) {
            Text(
                stringResource(R.string.lookup_choose_leg),
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 16.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                lookup.legs.forEachIndexed { i, s ->
                    SuggestionRow(s, Shapes.segmented(i, lookup.legs.size)) { onLeg(i) }
                }
            }
        }
        if (suggestions.isNotEmpty() && lookup !is LookupUi.Choose) {
            Text(
                stringResource(if (draft.flightNumber.isBlank()) R.string.suggest_recent else R.string.suggest_past),
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 16.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                suggestions.forEachIndexed { i, s ->
                    SuggestionRow(s, Shapes.segmented(i, suggestions.size)) { onSuggestion(s) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(
                when {
                    lookup == LookupUi.NotFound -> R.string.lookup_not_found
                    lookup == LookupUi.Failed -> R.string.lookup_failed
                    lookup is LookupUi.Choose -> R.string.lookup_choose_or_continue
                    lookupAvailable -> R.string.lookup_hint
                    code != null && suggestions.isEmpty() -> R.string.lookup_unavailable_continue
                    else -> R.string.lookup_unavailable
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (code == null) {
            Row(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.tertiaryContainer)
                    .clickable(role = Role.Button, onClick = onManual)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = c.onTertiaryContainer)
                Text(stringResource(R.string.enter_manually), style = MaterialTheme.typography.titleSmall, color = c.onTertiaryContainer)
            }
        }
    }
    if (picking) {
        DateDialog(draft.date ?: today, onDismiss = { picking = false }) { d -> edit { it.copy(date = d) }; picking = false }
    }
}

@Composable
private fun ImportEntryTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(c.secondaryContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = c.onSecondaryContainer, modifier = Modifier.size(24.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSecondaryContainer, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSecondaryContainer, maxLines = 1)
        }
    }
}

@Composable
private fun SuggestionRow(s: RouteSuggestion, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val clock = LocalPrefs.current.clock
    val time = remember(clock) { HomeViewModel.formats(clock = clock).time }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AirlineMark(s.code.airline, size = 36.dp)
        Column(Modifier.weight(1f)) {
            Text(
                "${s.code.airline}${s.code.number} · ${s.from.iata} → ${s.to.iata}",
                style = MaterialTheme.typography.titleSmall,
                color = c.onSurface,
            )
            Text(
                "${s.departure.format(time)} – ${s.arrival.format(time)} · ${mediumDate(s.lastFlown)}",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

// endregion

// region Manual

private fun Airport.display() = "$iata · " + if (name == city) city else "$city $name"

@Composable
private fun ColumnScope.ManualStep(
    state: AddFlightUiState,
    edit: ((FlightDraft) -> FlightDraft) -> Unit,
    onContinue: () -> Unit,
) {
    val draft = state.draft
    val errors = if (state.showErrors) draft.errors() else emptySet()
    var fromQuery by rememberSaveable { mutableStateOf(draft.from?.display().orEmpty()) }
    var toQuery by rememberSaveable { mutableStateOf(draft.to?.display().orEmpty()) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val fromInteraction = remember { MutableInteractionSource() }
    val toInteraction = remember { MutableInteractionSource() }
    val fromFocused by fromInteraction.collectIsFocusedAsState()
    val toFocused by toInteraction.collectIsFocusedAsState()
    val suggesting = (fromFocused && draft.from == null && fromQuery.isNotBlank()) ||
        (toFocused && draft.to == null && toQuery.isNotBlank())

    StepBody(bottom = {
        PrimaryButton(stringResource(R.string.continue_), onClick = { focus.clearFocus(); onContinue() }, icon = Icons.AutoMirrored.Rounded.ArrowForward)
    }) {
        Box {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AirportField(
                    label = stringResource(R.string.field_from),
                    icon = Icons.Rounded.FlightTakeoff,
                    query = fromQuery,
                    selected = draft.from,
                    interaction = fromInteraction,
                    isError = DraftError.From in errors || DraftError.SameAirport in errors,
                    onQuery = { q -> fromQuery = q; if (draft.from != null) edit { it.copy(from = null) } },
                    onPick = { a -> fromQuery = a.display(); edit { it.copy(from = a) }; focus.clearFocus() },
                )
                AirportField(
                    label = stringResource(R.string.field_to),
                    icon = Icons.Rounded.FlightLand,
                    query = toQuery,
                    selected = draft.to,
                    interaction = toInteraction,
                    isError = DraftError.To in errors || DraftError.SameAirport in errors,
                    onQuery = { q -> toQuery = q; if (draft.to != null) edit { it.copy(to = null) } },
                    onPick = { a -> toQuery = a.display(); edit { it.copy(to = a) }; focus.clearFocus() },
                )
            }
            // Swap sits on the seam between From and To (hidden while suggestions are open).
            if (!suggesting) Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-40).dp, y = 52.dp)
                    .size(44.dp, 40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .clickable(role = Role.Button) {
                        val (f, t) = fromQuery to toQuery
                        fromQuery = t; toQuery = f
                        edit { it.copy(from = it.to, to = it.from) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(R.string.swap_airports), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldTile(
                stringResource(R.string.field_date), draft.date?.let { shortDate(it) }, { dialog = "date" },
                Modifier.weight(1.1f), icon = Icons.Rounded.CalendarMonth, isError = DraftError.Date in errors,
            )
            TimeField(
                stringResource(R.string.field_departs), draft.departure, DraftError.Departure in errors, Modifier.weight(1f),
            ) { t -> edit { it.copy(departure = t) } }
            TimeField(
                stringResource(R.string.field_arrives), draft.arrival, DraftError.Arrival in errors, Modifier.weight(1f),
            ) { t -> edit { it.copy(arrival = t) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val code = parseFlightCode(draft.flightNumber)
            FieldTile(
                stringResource(R.string.field_airline),
                code?.let { Airlines.name(it.airline) },
                onClick = {},
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Flight,
                placeholder = stringResource(R.string.airline_from_code),
            )
            FlyTextField(
                value = draft.flightNumber,
                onValueChange = { v -> edit { it.copy(flightNumber = v.take(8)) } },
                label = stringResource(R.string.field_flight_no),
                icon = Icons.Rounded.Tag,
                placeholder = "QF401",
                allCaps = true,
                isError = DraftError.FlightNumber in errors,
                clearable = false,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
        }

        val km = draft.distanceKm()
        val schedule = draft.schedule()
        if (km != null) {
            Row(
                Modifier.padding(start = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Straighten, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                val summary = if (schedule != null) {
                    stringResource(R.string.route_summary_full, formatDistance(km), formatDuration(schedule.duration))
                } else {
                    stringResource(R.string.route_summary_km, formatDistance(km))
                }
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (errors.isNotEmpty()) {
            Text(
                stringResource(if (DraftError.SameAirport in errors) R.string.error_same_airport else R.string.error_fill_fields),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }

    when (dialog) {
        "date" -> DateDialog(draft.date ?: LocalDate.now(), onDismiss = { dialog = null }) { d -> edit { it.copy(date = d) }; dialog = null }
    }
}

@Composable
private fun AirportField(
    label: String,
    icon: ImageVector,
    query: String,
    selected: Airport?,
    interaction: MutableInteractionSource,
    isError: Boolean,
    onQuery: (String) -> Unit,
    onPick: (Airport) -> Unit,
) {
    val focused by interaction.collectIsFocusedAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlyTextField(
            value = query,
            onValueChange = onQuery,
            label = label,
            icon = icon,
            placeholder = stringResource(R.string.airport_placeholder),
            isError = isError,
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
        )
        if (focused && selected == null && query.isNotBlank()) {
            AirportSuggestions(Airports.search(query), onPick)
        }
    }
}

@Composable
private fun AirportSuggestions(results: List<Airport>, onPick: (Airport) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceContainerLow)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (results.isEmpty()) {
            Text(
                stringResource(R.string.no_airport_match),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        results.forEachIndexed { i, a ->
            val top = i == 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (top) c.surfaceContainerHigh else c.surfaceContainerLow)
                    .clickable(role = Role.Button) { onPick(a) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(52.dp, 36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (top) c.primary else c.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(a.iata, style = MaterialTheme.typography.titleSmall, color = if (top) c.onPrimary else c.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text(a.displayName, style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1)
                    Text(
                        "${a.city}, ${Locale.Builder().setRegion(a.countryCode).build().displayCountry}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// endregion

// region Details

@Composable
private fun ColumnScope.DetailsStep(
    state: AddFlightUiState,
    edit: ((FlightDraft) -> FlightDraft) -> Unit,
    onSave: () -> Unit,
) {
    val draft = state.draft
    val clock = LocalPrefs.current.clock
    val formats = remember(clock) { HomeViewModel.formats(clock = clock) }
    val preview = remember(draft, formats) { draft.toEntity(Instant.now())?.toItem(formats) }
    StepBody(bottom = {
        PrimaryButton(stringResource(if (state.editing) R.string.save_changes else R.string.save_flight), onClick = onSave, icon = Icons.Rounded.Check, enabled = !state.saving)
    }) {
        if (preview != null) UpcomingFlightCard(preview, onClick = null)

        Label(R.string.row_seat)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlyTextField(
                value = draft.seat,
                onValueChange = { v -> edit { it.copy(seat = v.take(4)) } },
                label = stringResource(R.string.row_seat),
                icon = Icons.Rounded.AirlineSeatReclineNormal,
                placeholder = "14A",
                allCaps = true,
                clearable = false,
                modifier = Modifier.width(140.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
            )
            seatPosition(draft.seat, null)?.let { pos ->
                val label = when (pos) {
                    SeatPosition.Window -> R.string.seat_window
                    SeatPosition.Middle -> R.string.seat_middle
                    SeatPosition.Aisle -> R.string.seat_aisle
                }
                ChoiceChip(stringResource(label), selected = true, onClick = {}, leading = Icons.Rounded.Check)
            }
        }

        Label(R.string.row_cabin)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Cabin.Economy to R.string.cabin_economy,
                Cabin.PremiumEconomy to R.string.cabin_premium_short,
                Cabin.Business to R.string.cabin_business,
                Cabin.First to R.string.cabin_first,
            ).forEach { (cabin, label) ->
                ChoiceChip(stringResource(label), draft.cabin == cabin, onClick = { edit { it.copy(cabin = cabin) } })
            }
        }

        Label(R.string.row_purpose)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                TripPurpose.Leisure to R.string.purpose_leisure,
                TripPurpose.Business to R.string.purpose_business,
                TripPurpose.Other to R.string.purpose_other,
            ).forEach { (purpose, label) ->
                ChoiceChip(stringResource(label), draft.purpose == purpose, onClick = { edit { it.copy(purpose = purpose) } })
            }
        }

        Spacer(Modifier.height(4.dp))
        FlyTextField(
            value = draft.notes,
            onValueChange = { v -> edit { it.copy(notes = v) } },
            label = stringResource(R.string.field_notes),
            icon = Icons.AutoMirrored.Rounded.Notes,
            placeholder = stringResource(R.string.notes_placeholder),
            singleLine = false,
            clearable = false,
        )

        MoreDetails(draft, edit)
    }
}

/** Optional fields, collapsed unless the flight already has some of them. */
@Composable
private fun MoreDetails(draft: FlightDraft, edit: ((FlightDraft) -> FlightDraft) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(draft.hasMoreDetails) }
    val c = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "moreChevron")
    Row(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { expanded = !expanded }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.more_details), style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            if (!expanded) Text(stringResource(R.string.more_details_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.rotate(rotation))
    }
    AnimatedVisibility(expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val code = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlyTextField(
                    value = draft.departureTerminal,
                    onValueChange = { v -> edit { it.copy(departureTerminal = v.take(4)) } },
                    label = stringResource(R.string.field_dep_terminal),
                    placeholder = "T1",
                    allCaps = true,
                    clearable = false,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = code,
                )
                FlyTextField(
                    value = draft.arrivalTerminal,
                    onValueChange = { v -> edit { it.copy(arrivalTerminal = v.take(4)) } },
                    label = stringResource(R.string.field_arr_terminal),
                    placeholder = "T3",
                    allCaps = true,
                    clearable = false,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = code,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlyTextField(
                    value = draft.gate,
                    onValueChange = { v -> edit { it.copy(gate = v.take(5)) } },
                    label = stringResource(R.string.tile_gate),
                    placeholder = "24",
                    allCaps = true,
                    clearable = false,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = code,
                )
                FlyTextField(
                    value = draft.bookingRef,
                    onValueChange = { v -> edit { it.copy(bookingRef = v.take(8)) } },
                    label = stringResource(R.string.row_booking_ref),
                    placeholder = "ABC123",
                    allCaps = true,
                    clearable = false,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = code,
                )
            }
            FlyTextField(
                value = draft.aircraft,
                onValueChange = { v -> edit { it.copy(aircraft = v.take(40)) } },
                label = stringResource(R.string.field_aircraft),
                icon = Icons.Rounded.Flight,
                placeholder = "Boeing 737-800",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            FlyTextField(
                value = draft.registration,
                onValueChange = { v -> edit { it.copy(registration = v.take(10)) } },
                label = stringResource(R.string.row_registration),
                icon = Icons.Rounded.Tag,
                placeholder = "VH-VXA",
                allCaps = true,
                keyboardOptions = code.copy(imeAction = ImeAction.Done),
            )
        }
    }
}

@Composable
private fun Label(res: Int) {
    Text(
        stringResource(res),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
    )
}

// endregion

// region Pickers & formatting

@Composable
private fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) { DatePicker(state) }
}

/** 24-hour time typed as digits on the number pad ("1835" → 18:35). */
@Composable
private fun TimeField(label: String, value: LocalTime?, isError: Boolean, modifier: Modifier, onChange: (LocalTime?) -> Unit) {
    var digits by rememberSaveable { mutableStateOf(value?.toDigits().orEmpty()) }
    val invalid = digits.length >= 3 && parseTimeDigits(digits) == null
    FlyTextField(
        value = digits,
        onValueChange = { v ->
            digits = v.filter(Char::isDigit).take(4)
            onChange(parseTimeDigits(digits))
        },
        label = label,
        placeholder = "--:--",
        isError = isError || invalid,
        clearable = false,
        visualTransformation = TimeDigitsTransformation,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
    )
}

private fun shortDate(d: LocalDate): String = DateTimeFormatter.ofPattern(
    android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMM"),
).format(d)
private fun mediumDate(d: LocalDate): String = DateTimeFormatter.ofPattern(
    android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"),
).format(d)

// endregion
