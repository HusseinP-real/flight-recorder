package app.flyrecorder.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Wallpaper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.BuildConfig
import app.flyrecorder.R
import app.flyrecorder.data.online.OnlineAiPrefs
import app.flyrecorder.data.ClockFormat
import app.flyrecorder.data.AppLanguage
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Key
import app.flyrecorder.data.DistanceUnit
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.components.ListRow
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.FlyMotion
import app.flyrecorder.ui.theme.Shapes
import app.flyrecorder.ui.theme.ThemeSeed
import app.flyrecorder.ui.theme.seedScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Switch
import app.flyrecorder.data.scan.OnDeviceModelStatus

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onImportFlighty: () -> Unit,
    onOnlineAi: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val prefs = LocalPrefs.current
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportJson)
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(viewModel::exportCsv)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::readBackup)
    }
    val message by viewModel.message.collectAsState()
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        val r = context.resources
        val text = when (m) {
            is BackupMessage.Exported -> r.getQuantityString(R.plurals.backup_exported, m.count, m.count)
            is BackupMessage.Restored -> r.getQuantityString(R.plurals.backup_restored, m.count, m.count)
            BackupMessage.NothingNew -> r.getString(R.string.backup_nothing_new)
            BackupMessage.NotABackup -> r.getString(R.string.backup_not_a_backup)
            BackupMessage.TooNew -> r.getString(R.string.backup_too_new)
            BackupMessage.Failed -> r.getString(R.string.backup_failed)
            is BackupMessage.SamplesAdded -> r.getQuantityString(R.plurals.samples_added, m.count, m.count)
            BackupMessage.SamplesAlreadyLoaded -> r.getString(R.string.samples_already_loaded)
        }
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        viewModel.messageShown()
    }
    val pending by viewModel.pending.collectAsState()
    val modelStatus by viewModel.modelStatus.collectAsState()
    val selectedText by viewModel.selectedText.collectAsState()
    var showModelInfo by rememberSaveable { mutableStateOf(false) }
    if (showModelInfo) {
        ModelInfoDialog(
            status = modelStatus,
            onDownload = { showModelInfo = false; viewModel.downloadModel() },
            onDismiss = { showModelInfo = false },
        )
    }
    var confirmSamples by rememberSaveable { mutableStateOf(false) }
    var pickLanguage by rememberSaveable { mutableStateOf(false) }
    if (pickLanguage) {
        LanguageDialog(
            current = prefs.language,
            onPick = { pickLanguage = false; viewModel.setLanguage(it) },
            onDismiss = { pickLanguage = false },
        )
    }
    if (confirmSamples) {
        AlertDialog(
            onDismissRequest = { confirmSamples = false },
            icon = { Icon(Icons.Rounded.Science, contentDescription = null) },
            title = { Text(stringResource(R.string.samples_title)) },
            text = { Text(stringResource(R.string.samples_body)) },
            confirmButton = {
                TextButton(onClick = { confirmSamples = false; viewModel.loadSamples() }) { Text(stringResource(R.string.samples_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmSamples = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    pending?.let { p -> RestoreDialog(p, onConfirm = viewModel::confirmRestore, onDismiss = viewModel::cancelRestore) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = 48.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp)) {
            FilledTonalIconButton(
                onClick = onBack,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = c.surfaceContainerHigh, contentColor = c.onSurfaceVariant),
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) }
        }
        Text(
            stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineLarge,
            color = c.onSurface,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
        )

        Column(Modifier.padding(horizontal = 16.dp)) {
            Header(R.string.settings_theme)
            Column(
                Modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainer).padding(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(
                        ThemeSeed.Wallpaper to R.string.theme_wallpaper,
                        ThemeSeed.Sky to R.string.theme_sky,
                        ThemeSeed.Dusk to R.string.theme_dusk,
                        ThemeSeed.Aurora to R.string.theme_aurora,
                        ThemeSeed.RedEye to R.string.theme_redeye,
                    ).forEach { (seed, label) ->
                        Swatch(seed, stringResource(label), prefs.seed == seed) { viewModel.setSeed(seed) }
                    }
                }
                Text(
                    stringResource(R.string.settings_appearance),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        Triple(DarkMode.Light, R.string.dark_light, Icons.Rounded.LightMode),
                        Triple(DarkMode.Dark, R.string.dark_dark, Icons.Rounded.DarkMode),
                        Triple(DarkMode.System, R.string.dark_system, Icons.Rounded.SettingsBrightness),
                    ).forEachIndexed { i, (mode, label, icon) ->
                        Segment(stringResource(label), icon, prefs.darkMode == mode, i, Modifier.weight(1f)) { viewModel.setDarkMode(mode) }
                    }
                }
            }

            Header(R.string.settings_units)
            ListRow(
                icon = Icons.Rounded.Straighten,
                label = stringResource(R.string.settings_distance),
                value = stringResource(if (prefs.distance == DistanceUnit.Km) R.string.distance_km else R.string.distance_mi),
                shape = Shapes.segmented(0, 3),
                modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(0, 3)).clickable {
                    viewModel.setDistance(if (prefs.distance == DistanceUnit.Km) DistanceUnit.Mi else DistanceUnit.Km)
                },
            )
            ListRow(
                icon = Icons.Rounded.Schedule,
                label = stringResource(R.string.settings_time_format),
                value = stringResource(if (prefs.clock == ClockFormat.H24) R.string.clock_24 else R.string.clock_12),
                shape = Shapes.segmented(1, 3),
                modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(1, 3)).clickable {
                    viewModel.setClock(if (prefs.clock == ClockFormat.H24) ClockFormat.H12 else ClockFormat.H24)
                },
            )
            ListRow(
                icon = Icons.Rounded.Translate,
                label = stringResource(R.string.settings_language),
                value = languageName(prefs.language),
                shape = Shapes.segmented(2, 3),
                modifier = Modifier.clip(Shapes.segmented(2, 3)).clickable { pickLanguage = true },
            )

            Header(R.string.flight_data_section)
            ListRow(
                icon = Icons.Rounded.Cloud,
                label = stringResource(R.string.data_source),
                value = "AviationStack",
                shape = Shapes.segmented(0, 2),
                modifier = Modifier.padding(bottom = 2.dp),
            )
            val connected = BuildConfig.AVIATIONSTACK_KEY.isNotBlank()
            ListRow(
                icon = Icons.Rounded.Key,
                label = stringResource(R.string.api_key),
                value = stringResource(if (connected) R.string.api_key_connected else R.string.api_key_missing),
                shape = Shapes.segmented(1, 2),
            )

            Header(R.string.settings_import_pictures)
            ImportFromPictures(
                modelStatus = modelStatus,
                selectedText = selectedText,
                boardingPassScanner = prefs.boardingPassScanner,
                onlineAi = prefs.onlineAi,
                onOnlineAi = onOnlineAi,
                onModelClick = { showModelInfo = true },
                onSelectedText = viewModel::setSelectedText,
                onBoardingPassScanner = viewModel::setBoardingPassScanner,
            )

            Header(R.string.data_section)
            ListRow(
                icon = Icons.Rounded.FileDownload,
                label = stringResource(R.string.import_flighty),
                value = null,
                shape = Shapes.segmented(0, 5),
                modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(0, 5)).clickable(onClick = onImportFlighty),
                trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            )
            ListRow(
                icon = Icons.Rounded.Backup,
                label = stringResource(R.string.export_backup),
                value = stringResource(R.string.export_backup_value),
                shape = Shapes.segmented(1, 5),
                modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(1, 5)).clickable {
                    exportJson.launch(viewModel.backupFileName())
                },
            )
            ListRow(
                icon = Icons.Rounded.TableChart,
                label = stringResource(R.string.export_csv),
                value = stringResource(R.string.export_csv_value),
                shape = Shapes.segmented(2, 5),
                modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(2, 5)).clickable {
                    exportCsv.launch(viewModel.csvFileName())
                },
            )
            ListRow(
                icon = Icons.Rounded.Restore,
                label = stringResource(R.string.restore_backup),
                value = null,
                shape = Shapes.segmented(3, 5),
                modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(3, 5)).clickable {
                    restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
                trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            )
            ListRow(
                icon = Icons.Rounded.Science,
                label = stringResource(R.string.load_samples),
                value = null,
                shape = Shapes.segmented(4, 5),
                modifier = Modifier.clip(Shapes.segmented(4, 5)).clickable { confirmSamples = true },
                trailingIcon = Icons.Rounded.Add,
            )

            Header(R.string.settings_about)
            ListRow(
                icon = Icons.Rounded.Info,
                label = stringResource(R.string.settings_version),
                value = BuildConfig.VERSION_NAME,
                shape = Shapes.segmented(0, 2),
                modifier = Modifier.padding(bottom = 2.dp),
            )
            ListRow(
                icon = Icons.Rounded.Description,
                label = stringResource(R.string.settings_data_sources),
                value = stringResource(R.string.data_sources_value),
                shape = Shapes.segmented(1, 2),
            )
        }
    }
}

/** Settings → Import from pictures (Figma 75:1235). */
@Composable
private fun ImportFromPictures(
    modelStatus: OnDeviceModelStatus,
    selectedText: Boolean,
    boardingPassScanner: Boolean,
    onlineAi: OnlineAiPrefs,
    onOnlineAi: () -> Unit,
    onModelClick: () -> Unit,
    onSelectedText: (Boolean) -> Unit,
    onBoardingPassScanner: (Boolean) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val on = stringResource(R.string.setting_on)
    val off = stringResource(R.string.setting_off)
    // Spotting flights in new screenshots is built in a later step: shown, off and not yet switchable.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
            .clip(Shapes.segmented(0, 5))
            .background(c.surfaceContainer)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.Screenshot, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.spot_screenshots), style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            Text(
                stringResource(R.string.spot_screenshots_sub) + stringResource(R.string.spot_screenshots_later),
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
        }
        Switch(checked = false, onCheckedChange = null, enabled = false)
    }
    ListRow(
        icon = Icons.Rounded.Memory,
        label = stringResource(R.string.on_device_models),
        value = modelStatusLabel(modelStatus),
        shape = Shapes.segmented(1, 5),
        modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(1, 5)).clickable(onClick = onModelClick),
    )
    ListRow(
        icon = Icons.Rounded.Cloud,
        label = stringResource(R.string.online_ai),
        value = onlineRowValue(onlineAi, onlineAi.provider in rememberOnlineKeysSaved()),
        shape = Shapes.segmented(2, 5),
        modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(2, 5)).clickable(onClick = onOnlineAi),
    )
    ListRow(
        icon = Icons.Rounded.TextFields,
        label = stringResource(R.string.selected_text_setting),
        value = if (selectedText) on else off,
        shape = Shapes.segmented(3, 5),
        modifier = Modifier.padding(bottom = 2.dp).clip(Shapes.segmented(3, 5))
            .toggleable(value = selectedText, role = Role.Switch, onValueChange = onSelectedText),
    )
    ListRow(
        icon = Icons.Rounded.QrCodeScanner,
        label = stringResource(R.string.boarding_pass_scanner_setting),
        value = if (boardingPassScanner) on else off,
        shape = Shapes.segmented(4, 5),
        modifier = Modifier.clip(Shapes.segmented(4, 5))
            .toggleable(value = boardingPassScanner, role = Role.Switch, onValueChange = onBoardingPassScanner),
    )
    Row(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp).offset(y = 1.dp))
        Text(privacyNoteText(onlineAi, settings = true), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun modelStatusLabel(s: OnDeviceModelStatus): String = when (s) {
    OnDeviceModelStatus.Checking -> stringResource(R.string.model_checking)
    OnDeviceModelStatus.Unsupported -> stringResource(R.string.model_unsupported)
    OnDeviceModelStatus.Downloadable -> stringResource(R.string.model_downloadable)
    is OnDeviceModelStatus.Downloading ->
        if (s.bytes > 0) stringResource(R.string.model_downloading_mb, s.bytes / 1_000_000) else stringResource(R.string.model_downloading)
    is OnDeviceModelStatus.Ready -> "Gemini Nano"
}

@Composable
private fun ModelInfoDialog(status: OnDeviceModelStatus, onDownload: () -> Unit, onDismiss: () -> Unit) {
    val body = when (status) {
        is OnDeviceModelStatus.Ready -> stringResource(R.string.model_ready_body) +
            (status.modelName.takeIf { it.isNotBlank() }?.let { "\n\n" + stringResource(R.string.model_version, it) } ?: "")
        OnDeviceModelStatus.Downloadable -> stringResource(R.string.model_downloadable_body)
        is OnDeviceModelStatus.Downloading -> stringResource(R.string.model_downloading_body)
        OnDeviceModelStatus.Checking, OnDeviceModelStatus.Unsupported -> stringResource(R.string.model_unsupported_body)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
        title = { Text(stringResource(R.string.on_device_models)) },
        text = { Text(body) },
        confirmButton = {
            if (status == OnDeviceModelStatus.Downloadable) {
                TextButton(onClick = onDownload) { Text(stringResource(R.string.model_download)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
            }
        },
        dismissButton = if (status == OnDeviceModelStatus.Downloadable) {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
        } else null,
    )
}

/** Each language is named in itself, so it's findable whatever the app is showing. */
@Composable
private fun languageName(l: AppLanguage): String = when (l) {
    AppLanguage.System -> stringResource(R.string.language_system)
    AppLanguage.English -> "English"
    AppLanguage.Chinese -> "简体中文"
}

@Composable
private fun LanguageDialog(current: AppLanguage, onPick: (AppLanguage) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            Column {
                AppLanguage.entries.forEach { l ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(selected = l == current, role = Role.RadioButton) { onPick(l) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = l == current, onClick = null)
                        Spacer(Modifier.size(12.dp))
                        Text(languageName(l), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RestoreDialog(p: PendingRestore, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val body = buildList {
        add(pluralStringResource(R.plurals.restore_body, p.fresh.size, p.fresh.size))
        if (p.duplicates > 0) add(pluralStringResource(R.plurals.restore_duplicates, p.duplicates, p.duplicates))
        if (p.skipped > 0) add(pluralStringResource(R.plurals.restore_skipped, p.skipped, p.skipped))
    }.joinToString(" ")
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
        title = { Text(stringResource(R.string.restore_title)) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.restore_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Header(res: Int) = SectionHeader(stringResource(res), Modifier.offset(x = (-16).dp), top = 20.dp)

/** Theme swatch: a circle split into the seed's primary (top), container and tertiary (bottom). */
@Composable
private fun Swatch(seed: ThemeSeed, label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val dark = when (LocalPrefs.current.darkMode) {
        DarkMode.Light -> false
        DarkMode.Dark -> true
        DarkMode.System -> isSystemInDarkTheme()
    }
    val ring by animateColorAsState(if (selected) c.primary else c.surfaceContainer, FlyMotion.fastEffects(), label = "swatchRing")
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(60.dp).border(2.dp, ring, RoundedCornerShape(20.dp)).padding(5.dp), contentAlignment = Alignment.Center) {
            if (seed == ThemeSeed.Wallpaper) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(c.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(22.dp))
                }
            } else {
                val s = seedScheme(seed, dark)
                Canvas(Modifier.fillMaxSize().clip(CircleShape)) {
                    drawRect(s.primary, size = Size(size.width, size.height / 2))
                    drawRect(s.primaryContainer, Offset(0f, size.height / 2), Size(size.width / 2, size.height / 2))
                    drawRect(s.tertiaryContainer, Offset(size.width / 2, size.height / 2), Size(size.width / 2, size.height / 2))
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(18.dp).clip(CircleShape).background(c.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(13.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) c.onSurface else c.onSurfaceVariant)
    }
}

/** Connected button group segment (outer corners round, inner corners small). */
@Composable
private fun Segment(label: String, icon: ImageVector, selected: Boolean, index: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primary else c.surfaceContainerHigh, FlyMotion.fastEffects(), label = "segBg")
    val fg by animateColorAsState(if (selected) c.onPrimary else c.onSurfaceVariant, FlyMotion.fastEffects(), label = "segFg")
    val outer = 24.dp; val inner = 8.dp
    val shape = if (selected) RoundedCornerShape(outer) else RoundedCornerShape(
        topStart = if (index == 0) outer else inner, bottomStart = if (index == 0) outer else inner,
        topEnd = if (index == 2) outer else inner, bottomEnd = if (index == 2) outer else inner,
    )
    Row(
        modifier
            .height(48.dp)
            .clip(shape)
            .background(bg)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (selected) Icons.Rounded.Check else icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = fg)
    }
}
