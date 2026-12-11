@file:OptIn(ExperimentalLayoutApi::class)

package app.flyrecorder.ui.scan

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.Airlines
import app.flyrecorder.data.scan.FoundBit
import app.flyrecorder.data.scan.ImportCandidate
import app.flyrecorder.data.scan.OcrBox
import app.flyrecorder.data.scan.UncertainField
import app.flyrecorder.data.scan.UncertaintyKind
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.add.AddFlightScreen
import app.flyrecorder.ui.add.AddFlightViewModel
import app.flyrecorder.ui.add.FlightDraft
import app.flyrecorder.ui.add.parseFlightCode
import app.flyrecorder.ui.add.schedule
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.PolygonShape
import app.flyrecorder.ui.components.PrimaryButton
import app.flyrecorder.ui.home.HomeViewModel
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.theme.FlyMotion
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Radius
import app.flyrecorder.ui.theme.Shapes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Cookie9Shape = PolygonShape(
    RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.80f, rounding = CornerRounding(0.45f)),
)

@Composable
fun PictureImportScreen(
    imageUri: String? = null,
    bcbpRaw: String? = null,
    sharedText: String? = null,
    onClose: () -> Unit,
    onOpenFlight: (Long) -> Unit,
    onDoneMultiple: () -> Unit,
    onFillManual: (FlightDraft) -> Unit,
    vm: PictureImportViewModel = viewModel(factory = PictureImportViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    // Activity context, so the message follows the app's language.
    val context = androidx.compose.ui.platform.LocalContext.current
    val onlineFailure by vm.onlineFailure.collectAsStateWithLifecycle()
    LaunchedEffect(onlineFailure) {
        val (name, error) = onlineFailure ?: return@LaunchedEffect
        val reason = app.flyrecorder.ui.settings.onlineErrorText(context, error, name)
        android.widget.Toast.makeText(context, context.getString(R.string.online_failed_toast, name, reason), android.widget.Toast.LENGTH_LONG).show()
        vm.onlineFailureShown()
    }

    val repickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.startFromImage(uri)
    }
    val pickAnotherPicture = {
        repickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LaunchedEffect(imageUri, bcbpRaw, sharedText) {
        when {
            !imageUri.isNullOrBlank() -> vm.startFromImage(Uri.parse(imageUri))
            !bcbpRaw.isNullOrBlank() -> vm.startFromBcbp(bcbpRaw)
            !sharedText.isNullOrBlank() -> vm.startFromText(sharedText)
        }
    }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is ImportNavEvent.OpenFlight -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onOpenFlight(event.id)
                }
                ImportNavEvent.DoneMultiple -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDoneMultiple()
                }
                is ImportNavEvent.FillInManual -> onFillManual(event.draft)
            }
        }
    }

    // Inline candidate editing reuses AddFlightScreen in commit-only mode.
    val reviewState = state as? PictureImportUiState.Review
    val editingId = reviewState?.editingCandidateId
    if (reviewState != null && editingId != null) {
        val candidate = reviewState.review.candidates.firstOrNull { it.id == editingId }
        if (candidate != null) {
            BackHandler { vm.dismissEditCandidate() }
            key(editingId) {
                AddFlightScreen(
                    onClose = vm::dismissEditCandidate,
                    onSaved = {},
                    onCommitDraft = vm::applyEditedCandidate,
                    viewModel = viewModel(
                        key = "candidate-edit-$editingId",
                        factory = AddFlightViewModel.prefillFactory(candidate.draft, commitOnly = true),
                    ),
                )
            }
            return
        }
    }

    val topTitle = when (val s = state) {
        is PictureImportUiState.Reading -> when (s.reading.source) {
            ImportSourceKind.SelectedText -> R.string.scan_reading_text
            else -> R.string.scan_reading_picture
        }
        is PictureImportUiState.Review -> sourceTitleRes(s.review.source)
        is PictureImportUiState.NoFlight -> sourceTitleRes(s.source)
        PictureImportUiState.Unreadable -> R.string.scan_title_screenshot
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(
                onClick = onClose,
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
            }
            Text(
                stringResource(topTitle),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        when (val s = state) {
            is PictureImportUiState.Reading -> ReadingContent(s)
            is PictureImportUiState.Review -> ReviewContent(
                state = s,
                onToggle = vm::toggleCandidate,
                onEdit = vm::openEditCandidate,
                onSubmit = vm::submitSelected,
            )
            is PictureImportUiState.NoFlight -> NoFlightContent(
                state = s,
                onTryAnother = pickAnotherPicture,
                onFillRest = vm::fillInManualFromEmpty,
            )
            PictureImportUiState.Unreadable -> UnreadableContent(onTryAnother = pickAnotherPicture)
        }
    }
}

private fun sourceTitleRes(source: ImportSourceKind) = when (source) {
    ImportSourceKind.Screenshot -> R.string.scan_title_screenshot
    ImportSourceKind.BoardingPass -> R.string.scan_title_boarding_pass
    ImportSourceKind.SelectedText -> R.string.scan_title_selected_text
}

// region Reading (Figma 74:1223)

@Composable
private fun ReadingContent(state: PictureImportUiState.Reading) {
    val c = MaterialTheme.colorScheme
    val r = state.reading
    val progress by animateFloatAsState(
        targetValue = r.progress.coerceIn(0.05f, 0.98f),
        animationSpec = FlyMotion.fastEffects(),
        label = "scanProgress",
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier
                    .weight(progress)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.primary),
            )
            Box(
                Modifier
                    .weight((1f - progress).coerceAtLeast(0.02f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.secondaryContainer),
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(c.surfaceContainerHigh)
                .padding(12.dp),
        ) {
            val bmp = state.preview
            if (bmp != null) {
                val ratio = if (state.imageWidth > 0 && state.imageHeight > 0) {
                    (state.imageWidth.toFloat() / state.imageHeight.toFloat()).coerceIn(0.65f, 1.8f)
                } else {
                    1.2f
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .aspectRatio(ratio)
                        .clip(Shapes.Tile)
                        .background(c.surfaceContainerLowest),
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (r.boxes.isNotEmpty() && state.imageWidth > 0 && state.imageHeight > 0) {
                        val boxColor = c.primary
                        Canvas(Modifier.fillMaxSize()) {
                            drawOcrBoxes(r.boxes, state.imageWidth, state.imageHeight, boxColor)
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(Shapes.Tile)
                        .background(c.surfaceContainerLowest)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        state.rawTextPreview?.take(220).orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val online = r.onlineProvider
            if (online != null) {
                // Figma 78:1453: the phone has had its go; now the online model is reading.
                StepRow(
                    status = ReadingStepStatus.Done,
                    title = stringResource(R.string.scan_step_read_on_phone),
                    subtitle = if (r.localFound) {
                        stringResource(R.string.scan_step_phone_checking)
                    } else {
                        stringResource(R.string.scan_step_phone_none)
                    },
                    shape = Shapes.segmented(0, 3),
                )
                StepRow(
                    status = ReadingStepStatus.Active,
                    title = stringResource(R.string.scan_step_asking, online),
                    subtitle = stringResource(R.string.scan_step_sent_with_key),
                    shape = Shapes.segmented(1, 3),
                )
            } else {
                StepRow(
                    status = r.step1,
                    title = stringResource(R.string.scan_step_read_text),
                    subtitle = if (r.step1 == ReadingStepStatus.Done && r.readUnitCount > 0) {
                        pluralStringResource(
                            if (r.hasCjk) R.plurals.scan_chars_count else R.plurals.scan_words_count,
                            r.readUnitCount,
                            r.readUnitCount,
                        )
                    } else null,
                    shape = Shapes.segmented(0, 3),
                )
                StepRow(
                    status = r.step2,
                    title = stringResource(R.string.scan_step_finding),
                    subtitle = if (r.step2 != ReadingStepStatus.Pending && r.flightCount > 0) {
                        pluralStringResource(R.plurals.scan_flight_numbers_count, r.flightCount, r.flightCount)
                    } else null,
                    shape = Shapes.segmented(1, 3),
                )
            }
            StepRow(
                status = if (online != null) ReadingStepStatus.Pending else r.step3,
                title = stringResource(R.string.scan_step_matching),
                subtitle = null,
                shape = Shapes.segmented(2, 3),
            )
        }

        Row(
            Modifier
                .clip(Shapes.Pill)
                .background(c.tertiaryContainer)
                .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (r.onlineProvider != null) Icons.Rounded.Cloud else Icons.Rounded.Memory,
                contentDescription = null,
                tint = c.onTertiaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                when {
                    r.onlineProvider != null -> stringResource(R.string.scan_online_chip, r.onlineProvider)
                    r.usesModel -> stringResource(R.string.scan_on_this_phone_nano)
                    else -> stringResource(R.string.scan_on_this_phone)
                },
                style = MaterialTheme.typography.labelMedium,
                color = c.onTertiaryContainer,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOcrBoxes(
    boxes: List<OcrBox>,
    imageWidth: Int,
    imageHeight: Int,
    color: androidx.compose.ui.graphics.Color,
) {
    val scale = minOf(size.width / imageWidth, size.height / imageHeight)
    val offsetX = (size.width - imageWidth * scale) / 2f
    val offsetY = (size.height - imageHeight * scale) / 2f
    val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    val stroke = Stroke(width = 1.5.dp.toPx())
    boxes.take(30).forEach { b ->
        val tl = Offset(offsetX + b.left * scale, offsetY + b.top * scale)
        val sz = Size((b.right - b.left) * scale, (b.bottom - b.top) * scale)
        drawRoundRect(color = color.copy(alpha = 0.10f), topLeft = tl, size = sz, cornerRadius = corner)
        drawRoundRect(color = color.copy(alpha = 0.65f), topLeft = tl, size = sz, cornerRadius = corner, style = stroke)
    }
}

@Composable
private fun StepRow(
    status: ReadingStepStatus,
    title: String,
    subtitle: String?,
    shape: androidx.compose.ui.graphics.Shape,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (status) {
            ReadingStepStatus.Done -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
            ReadingStepStatus.Active -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = c.primary)
            ReadingStepStatus.Pending -> Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (status == ReadingStepStatus.Pending) c.onSurfaceVariant else c.onSurface,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
    }
}

// endregion

// region Review (Figma 73:1180)

@Composable
private fun ReviewContent(
    state: PictureImportUiState.Review,
    onToggle: (String) -> Unit,
    onEdit: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val review = state.review
    var rawExpanded by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SourceSummaryCard(
                source = review.source,
                timeLabel = review.sourceTimeLabel,
                spottedCount = review.candidates.size,
                preview = state.preview,
                rawText = review.rawText,
                expanded = rawExpanded,
                onToggleExpand = { rawExpanded = !rawExpanded },
            )

            Text(
                stringResource(
                    if (review.candidates.size == 1) R.string.scan_review_prompt_one else R.string.scan_review_prompt_many,
                ),
                style = MaterialTheme.typography.headlineMedium,
                color = c.onSurface,
            )

            review.candidates.forEach { candidate ->
                val selected = candidate.id in review.selectedIds
                CandidateCard(
                    candidate = candidate,
                    selected = selected,
                    onToggle = { onToggle(candidate.id) },
                    onEdit = { onEdit(candidate.id) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            val count = review.selectedCount
            PrimaryButton(
                text = if (count == 0) stringResource(R.string.scan_add_none)
                else pluralStringResource(R.plurals.scan_add_action, count, count),
                onClick = onSubmit,
                enabled = count > 0 && !review.saving,
                icon = Icons.Rounded.Add,
            )
        }
    }
}

@Composable
private fun SourceSummaryCard(
    source: ImportSourceKind,
    timeLabel: String,
    spottedCount: Int,
    preview: Bitmap?,
    rawText: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val resolvedTimeLabel = if (timeLabel.startsWith("today|")) {
        stringResource(R.string.scan_source_today, timeLabel.removePrefix("today|"))
    } else {
        timeLabel
    }
    val sourceTitle = when (source) {
        ImportSourceKind.Screenshot -> stringResource(R.string.scan_source_screenshot, resolvedTimeLabel)
        ImportSourceKind.BoardingPass -> stringResource(R.string.scan_source_boarding_pass, resolvedTimeLabel)
        ImportSourceKind.SelectedText -> stringResource(R.string.scan_source_selected_text, resolvedTimeLabel)
    }
    val spottedLabel = pluralStringResource(R.plurals.scan_flights_spotted, spottedCount, spottedCount)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.Li))
            .background(c.surfaceContainer)
            .clickable(enabled = rawText.isNotBlank(), role = Role.Button, onClick = onToggleExpand)
            .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 36.dp, height = 52.dp)
                        .clip(RoundedCornerShape(Radius.S)),
                )
            } else {
                Column(
                    Modifier
                        .size(width = 36.dp, height = 52.dp)
                        .clip(RoundedCornerShape(Radius.S))
                        .background(c.surfaceContainerHighest)
                        .padding(horizontal = 5.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    listOf(22.dp, 16.dp, 24.dp, 12.dp, 20.dp, 18.dp).forEach { w ->
                        Box(Modifier.size(width = w, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(c.outline))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(sourceTitle, style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.scan_source_sub, spottedLabel), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
            }
            if (rawText.isNotBlank()) {
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = c.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(expanded && rawText.isNotBlank()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.M))
                    .background(c.surfaceContainerHighest)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.scan_raw_text_label), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Text(rawText, style = MaterialTheme.typography.bodySmall, color = c.onSurface)
            }
        }
    }
}

@Composable
private fun CandidateCard(
    candidate: ImportCandidate,
    selected: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val draft = candidate.draft
    val code = parseFlightCode(draft.flightNumber)
    val airlineIata = code?.airline ?: draft.flightNumber.take(2)
    val airlineName = Airlines.name(airlineIata)
    val dateText = draft.date?.let { mediumDate(it) }

    if (candidate.alreadyLogged && !selected) {
        // Compact dimmed row for flights already in the logbook (Figma VA812).
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(c.surfaceContainerLow)
                .border(BorderStroke(1.dp, c.outlineVariant), RoundedCornerShape(24.dp))
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .padding(16.dp)
                .alpha(0.6f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CandidateCheckbox(selected = false)
            AirlineMark(airlineIata, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    "$airlineName ${draft.flightNumber}".trim(),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val routePart = if (draft.from != null && draft.to != null) "${draft.from.iata} → ${draft.to.iata}" else null
                Text(
                    listOfNotNull(dateText, routePart).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier
                    .clip(Shapes.Pill)
                    .background(c.surfaceContainerHigh)
                    .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.scan_in_your_log), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
        }
        return
    }

    val clock = LocalPrefs.current.clock
    val timeFmt = remember(clock) { HomeViewModel.formats(clock = clock).time }
    val borderColor = if (selected) c.primary else c.outlineVariant
    val borderWidth = if (selected) 2.dp else 1.dp
    val shape = RoundedCornerShape(24.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surfaceContainerLow)
            .border(BorderStroke(borderWidth, borderColor), shape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CandidateCheckbox(selected = selected)
            AirlineMark(airlineIata, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    "$airlineName ${draft.flightNumber}".trim(),
                    style = MaterialTheme.typography.titleSmall,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val seatStr = draft.seat.takeIf { it.isNotBlank() }?.let { stringResource(R.string.scan_seat_value, it) }
                val meta = listOfNotNull(dateText, draft.aircraft.takeIf { it.isNotBlank() }, seatStr).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                Modifier
                    .size(32.dp)
                    .clip(Shapes.Pill)
                    .clickable(role = Role.Button, onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit), tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    draft.from?.iata ?: "???",
                    style = FlyTheme.numeric.medium.copy(fontSize = 28.sp, lineHeight = 36.sp),
                    color = c.onSurface,
                )
                val fromPlace = listOfNotNull(draft.from?.city, draft.departureTerminal.takeIf { it.isNotBlank() }).joinToString(" ")
                if (fromPlace.isNotEmpty()) {
                    Text(fromPlace, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                CandidateTimeValue(
                    text = draft.departure?.format(timeFmt) ?: "--:--",
                    uncertain = UncertainField.DepartureTime in candidate.uncertain,
                    onClick = onEdit,
                )
            }

            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(1f).height(2.dp).background(c.outlineVariant))
                    Icon(Icons.Rounded.Flight, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp).rotate(90f))
                    Box(Modifier.weight(1f).height(2.dp).background(c.outlineVariant))
                }
                val dur = draft.schedule()?.duration
                if (dur != null) {
                    Text(formatDuration(dur), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    draft.to?.iata ?: "???",
                    style = FlyTheme.numeric.medium.copy(fontSize = 28.sp, lineHeight = 36.sp),
                    color = c.onSurface,
                )
                val toPlace = listOfNotNull(draft.to?.city, draft.arrivalTerminal.takeIf { it.isNotBlank() }).joinToString(" ")
                if (toPlace.isNotEmpty()) {
                    Text(toPlace, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                CandidateTimeValue(
                    text = draft.arrival?.format(timeFmt) ?: "--:--",
                    uncertain = UncertainField.ArrivalTime in candidate.uncertain,
                    onClick = onEdit,
                )
            }
        }

        val warningText = warningMessage(candidate.uncertaintyKind, draft.flightNumber)
        if (warningText != null) {
            val statusColors = FlyTheme.status
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(statusColors.delayedContainer)
                    .clickable(role = Role.Button, onClick = onEdit)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = statusColors.delayedOnContainer, modifier = Modifier.size(18.dp))
                Text(warningText, style = MaterialTheme.typography.bodySmall, color = statusColors.delayedOnContainer, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CandidateCheckbox(selected: Boolean) {
    val c = MaterialTheme.colorScheme
    if (selected) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(c.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(16.dp))
        }
    } else {
        Box(
            Modifier.size(22.dp).border(BorderStroke(2.dp, c.onSurfaceVariant), RoundedCornerShape(6.dp)),
        )
    }
}

@Composable
private fun CandidateTimeValue(text: String, uncertain: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    if (!uncertain) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            color = c.primary,
        )
    } else {
        val statusColors = FlyTheme.status
        Row(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(statusColors.delayedContainer)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                color = statusColors.delayedOnContainer,
            )
            Icon(Icons.AutoMirrored.Rounded.Help, contentDescription = null, tint = statusColors.delayedOnContainer, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun warningMessage(kind: UncertaintyKind?, flightNumber: String): String? = when (kind) {
    UncertaintyKind.ArrivalCutOffUsual -> stringResource(R.string.scan_warn_arr_cutoff, flightNumber)
    UncertaintyKind.ArrivalMissingUsual -> stringResource(R.string.scan_warn_arr_missing, flightNumber)
    UncertaintyKind.DepartureCutOffUsual -> stringResource(R.string.scan_warn_dep_cutoff, flightNumber)
    UncertaintyKind.DepartureMissingUsual -> stringResource(R.string.scan_warn_dep_missing, flightNumber)
    UncertaintyKind.TimeCutOffCheck -> stringResource(R.string.scan_warn_time_cutoff)
    UncertaintyKind.TimeMissingCheck -> stringResource(R.string.scan_warn_time_missing)
    UncertaintyKind.RouteMissingCheck -> stringResource(R.string.scan_warn_route_missing)
    UncertaintyKind.ReadByModelCheck -> stringResource(R.string.scan_warn_read_by_model)
    UncertaintyKind.ReadOnlineCheck -> stringResource(R.string.scan_warn_read_online)
    null -> null
}

// endregion

// region No Flight Found (Figma 75:1151)

@Composable
private fun NoFlightContent(
    state: PictureImportUiState.NoFlight,
    onTryAnother: () -> Unit,
    onFillRest: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val clock = LocalPrefs.current.clock
    val timeFmt = remember(clock) { HomeViewModel.formats(clock = clock).time }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(40.dp))
            Box(
                Modifier.size(160.dp).clip(Cookie9Shape).background(c.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.ImageSearch, contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(64.dp))
            }

            Text(
                stringResource(
                    if (state.source == ImportSourceKind.SelectedText) R.string.scan_no_flight_text else R.string.scan_no_flight_picture,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = c.onSurface,
                textAlign = TextAlign.Center,
            )

            Text(
                stringResource(
                    when {
                        state.bits.isNotEmpty() -> R.string.scan_no_flight_bits
                        state.source == ImportSourceKind.SelectedText -> R.string.scan_no_flight_empty_text
                        else -> R.string.scan_no_flight_empty_picture
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (state.bits.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.bits.forEach { bit ->
                        val (icon, label) = when (bit) {
                            is FoundBit.DateBit -> Icons.Rounded.CalendarToday to mediumDate(bit.date)
                            is FoundBit.AirportBit -> Icons.Rounded.FlightTakeoff to "${bit.airport.city} · ${bit.airport.iata}"
                            is FoundBit.TimeBit -> Icons.Rounded.Schedule to bit.time.format(timeFmt)
                            is FoundBit.SeatBit -> Icons.Rounded.AirlineSeatReclineNormal to stringResource(R.string.scan_seat_value, bit.seat)
                            is FoundBit.BookingRefBit -> Icons.Rounded.Tag to bit.ref
                        }
                        Row(
                            Modifier
                                .clip(Shapes.ChipResting)
                                .background(c.secondaryContainer)
                                .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = c.onSecondaryContainer, modifier = Modifier.size(18.dp))
                            Text(label, style = MaterialTheme.typography.titleSmall, color = c.onSecondaryContainer)
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Shapes.Tile)
                    .background(c.surfaceContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.scan_no_flight_tip), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }

        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(c.secondaryContainer)
                    .clickable(role = Role.Button, onClick = onTryAnother),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = c.onSecondaryContainer, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.scan_try_another), style = MaterialTheme.typography.titleMedium, color = c.onSecondaryContainer)
            }
            PrimaryButton(
                text = stringResource(R.string.scan_fill_rest),
                onClick = onFillRest,
                icon = Icons.Rounded.EditNote,
            )
        }
    }
}

@Composable
private fun UnreadableContent(onTryAnother: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(140.dp).clip(Cookie9Shape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ImageSearch, contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(56.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.scan_unreadable_picture), style = MaterialTheme.typography.titleLarge, color = c.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        PrimaryButton(stringResource(R.string.scan_try_another), onClick = onTryAnother, icon = Icons.Rounded.AddPhotoAlternate)
    }
}

// endregion

private fun mediumDate(d: LocalDate): String = DateTimeFormatter.ofPattern(
    android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"),
).format(d)
