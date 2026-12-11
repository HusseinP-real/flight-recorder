package app.flyrecorder.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.online.OnlineAiPrefs
import app.flyrecorder.data.online.OnlineMode
import app.flyrecorder.data.online.OnlinePolicy
import app.flyrecorder.data.online.OnlineProvider
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.theme.FlyMotion
import app.flyrecorder.ui.theme.Shapes

/** Settings → Import from pictures → Online AI (Figma 77:1276; Custom 78:1318). */
@Composable
fun OnlineAiScreen(
    onBack: () -> Unit,
    viewModel: OnlineAiViewModel = viewModel(factory = OnlineAiViewModel.Factory),
) {
    val c = MaterialTheme.colorScheme
    // Already loaded at the app root, so the fields start with the saved values.
    val prefs = app.flyrecorder.ui.LocalPrefs.current.onlineAi
    val masked by viewModel.masked.collectAsState()
    val connection by viewModel.connection.collectAsState()
    val provider = prefs.provider

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .imePadding()
            .padding(bottom = 48.dp),
    ) {
        Row(
            Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = c.surfaceContainerHigh, contentColor = c.onSurfaceVariant),
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) }
            Text(stringResource(R.string.online_ai), style = MaterialTheme.typography.headlineSmall, color = c.onSurface)
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            // Main switch.
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .clip(Shapes.Card)
                    .background(c.primaryContainer)
                    .toggleable(value = prefs.enabled, role = Role.Switch, onValueChange = viewModel::setEnabled)
                    .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.online_use), style = MaterialTheme.typography.headlineSmall, color = c.onPrimaryContainer)
                    Text(stringResource(R.string.online_use_sub), style = MaterialTheme.typography.bodyMedium, color = c.onPrimaryContainer)
                }
                Switch(checked = prefs.enabled, onCheckedChange = null)
            }

            Header(R.string.online_when)
            ModeRow(
                title = stringResource(R.string.online_when_needed),
                subtitle = stringResource(R.string.online_when_needed_sub),
                selected = prefs.mode == OnlineMode.WhenNeeded,
                index = 0,
            ) { viewModel.setMode(OnlineMode.WhenNeeded) }
            ModeRow(
                title = stringResource(R.string.online_every_time),
                subtitle = stringResource(R.string.online_every_time_sub),
                selected = prefs.mode == OnlineMode.EveryTime,
                index = 1,
            ) { viewModel.setMode(OnlineMode.EveryTime) }

            Header(R.string.online_provider)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OnlineProvider.entries.forEach { p ->
                    ProviderChip(p.label, selected = p == provider) { viewModel.setProvider(p) }
                }
            }
            if (provider == OnlineProvider.Custom) {
                Text(
                    stringResource(R.string.online_custom_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                )
            }

            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (provider == OnlineProvider.Custom) {
                    // Field text is local state (no dropped keystrokes); every change is saved.
                    var url by rememberSaveable { mutableStateOf(prefs.customBaseUrl) }
                    val bad = url.isNotBlank() && OnlinePolicy.normalizeBaseUrl(url) == null
                    SettingField(
                        icon = Icons.Rounded.Link,
                        label = stringResource(R.string.online_base_url),
                        value = url,
                        placeholder = "https://ai.example.com/v1",
                        error = if (bad) stringResource(R.string.online_base_url_invalid) else null,
                        keyboardType = KeyboardType.Uri,
                        onValueChange = { url = it; viewModel.setBaseUrl(it) },
                    )
                }
                KeyField(
                    provider = provider,
                    masked = masked[provider],
                    onSave = { viewModel.saveKey(provider, it) },
                    onClear = { viewModel.clearKey(provider) },
                )
                key(provider) {
                    var model by rememberSaveable { mutableStateOf(prefs.models[provider].orEmpty()) }
                    SettingField(
                        icon = Icons.Rounded.Psychology,
                        label = stringResource(R.string.online_model),
                        value = model,
                        placeholder = provider.defaultModel.ifBlank { "my-vision-model" },
                        // Empty means the default; say which one that is.
                        supporting = if (model.isBlank() && provider.defaultModel.isNotBlank()) {
                            stringResource(R.string.online_model_default, provider.defaultModel)
                        } else null,
                        keyboardType = KeyboardType.Ascii,
                        onValueChange = { model = it; viewModel.setModel(provider, it) },
                    )
                }
            }

            ConnectionRow(
                state = connection,
                providerName = provider.label,
                canTest = masked[provider] != null,
                onTest = viewModel::test,
            )

            Row(
                Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp).offset(y = 1.dp))
                Text(
                    if (provider == OnlineProvider.Custom) stringResource(R.string.online_footer_custom)
                    else stringResource(R.string.online_footer, provider.company),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun key(provider: OnlineProvider, content: @Composable () -> Unit) =
    androidx.compose.runtime.key(provider) { content() }

@Composable
private fun Header(res: Int) = SectionHeader(stringResource(res), Modifier.offset(x = (-16).dp), top = 20.dp)

@Composable
private fun ModeRow(title: String, subtitle: String, selected: Boolean, index: Int, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = Shapes.segmented(index, 2)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
            .clip(shape)
            .background(c.surfaceContainer)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProviderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surfaceContainerHigh, FlyMotion.fastEffects(), label = "chipBg")
    val fg by animateColorAsState(if (selected) c.onPrimaryContainer else c.onSurfaceVariant, FlyMotion.fastEffects(), label = "chipFg")
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        modifier = Modifier
            .clip(Shapes.Pill)
            .background(bg)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun SettingField(
    icon: ImageVector,
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    error: String? = null,
    supporting: String? = null,
) {
    val c = MaterialTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        shape = Shapes.Card,
        colors = fieldColors(),
    )
}

/**
 * The key is write-only: once saved, only its masked form is shown, with a button to remove it.
 * Typing a new one replaces it.
 */
@Composable
private fun KeyField(
    provider: OnlineProvider,
    masked: String?,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    if (masked != null) {
        Row(
            Modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainer)
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Rounded.Key, contentDescription = null, tint = c.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.online_api_key), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                Text(masked, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, maxLines = 1)
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.online_key_clear), tint = c.onSurfaceVariant)
            }
        }
        return
    }
    androidx.compose.runtime.key(provider) {
        var text by rememberSaveable { mutableStateOf("") }
        TextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.online_api_key)) },
            placeholder = { Text(stringResource(R.string.online_api_key_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
            trailingIcon = if (text.isNotBlank()) {
                {
                    IconButton(onClick = { onSave(text); text = "" }) {
                        Icon(Icons.Rounded.Save, contentDescription = stringResource(R.string.online_key_save))
                    }
                }
            } else null,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) { onSave(text); text = "" } }),
            shape = Shapes.Card,
            colors = fieldColors(),
        )
    }
}

@Composable
private fun fieldColors() = MaterialTheme.colorScheme.let { c ->
    TextFieldDefaults.colors(
        focusedContainerColor = c.surfaceContainer,
        unfocusedContainerColor = c.surfaceContainer,
        errorContainerColor = c.surfaceContainer,
        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        errorIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
    )
}

@Composable
private fun ConnectionRow(state: ConnectionState, providerName: String, canTest: Boolean, onTest: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (bg, fg) = when (state) {
            ConnectionState.Connected -> c.tertiaryContainer to c.onTertiaryContainer
            is ConnectionState.Failed -> c.errorContainer to c.onErrorContainer
            else -> c.surfaceContainerHigh to c.onSurfaceVariant
        }
        Row(
            Modifier.weight(1f, fill = false).clip(Shapes.Pill).background(bg).padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (state) {
                ConnectionState.Checking -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = fg)
                ConnectionState.Connected -> Icon(Icons.Rounded.CheckCircle, null, tint = fg, modifier = Modifier.size(18.dp))
                is ConnectionState.Failed -> Icon(Icons.Rounded.ErrorOutline, null, tint = fg, modifier = Modifier.size(18.dp))
                ConnectionState.NotChecked -> Icon(Icons.Rounded.HelpOutline, null, tint = fg, modifier = Modifier.size(18.dp))
            }
            Text(
                when (state) {
                    ConnectionState.NotChecked -> stringResource(R.string.online_status_not_checked)
                    ConnectionState.Checking -> stringResource(R.string.online_status_checking)
                    ConnectionState.Connected -> stringResource(R.string.online_status_connected)
                    is ConnectionState.Failed -> onlineErrorText(context, state.error, providerName)
                },
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onTest, enabled = canTest && state != ConnectionState.Checking) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(if (state == ConnectionState.NotChecked) R.string.online_test else R.string.online_test_again),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/** The value on the "Online AI" row in Settings: Off, or the provider. */
@Composable
fun onlineRowValue(prefs: OnlineAiPrefs, keySaved: Boolean): String = when {
    !prefs.enabled -> stringResource(R.string.setting_off)
    !keySaved -> stringResource(R.string.online_needs_key)
    else -> app.flyrecorder.data.online.PrivacyNote.providerName(prefs)
}

/** Providers with a saved key, straight from the vault (no key material, just which ones). */
@Composable
fun rememberOnlineKeysSaved(): Set<OnlineProvider> {
    val app = LocalContext.current.applicationContext as app.flyrecorder.FlyApplication
    val saved by app.container.keyVault.saved.collectAsState()
    return saved
}

/** The privacy line under the picture entries ([settings] = the longer Settings footer). */
@Composable
fun privacyNoteText(prefs: OnlineAiPrefs, settings: Boolean): String {
    val keys = rememberOnlineKeysSaved()
    return when (val note = app.flyrecorder.data.online.PrivacyNote.of(prefs, prefs.provider in keys)) {
        app.flyrecorder.data.online.PrivacyNote.OnPhoneOnly ->
            stringResource(if (settings) R.string.import_pictures_privacy else R.string.import_picture_privacy)
        is app.flyrecorder.data.online.PrivacyNote.OnlineIfNeeded ->
            stringResource(if (settings) R.string.settings_privacy_if_needed else R.string.add_privacy_if_needed, note.provider)
        is app.flyrecorder.data.online.PrivacyNote.OnlineEveryTime ->
            stringResource(if (settings) R.string.settings_privacy_every_time else R.string.add_privacy_every_time, note.provider)
    }
}
