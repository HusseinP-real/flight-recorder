package app.flyrecorder.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import app.flyrecorder.ui.theme.GlassRole
import app.flyrecorder.ui.theme.LocalSurfaceConditions
import app.flyrecorder.ui.theme.SolidReason
import app.flyrecorder.ui.theme.SurfaceStyle
import app.flyrecorder.ui.theme.solidReason
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.Airlines
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.theme.AirlineColourMode
import app.flyrecorder.ui.theme.AirlineScheme
import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.Shapes
import app.flyrecorder.ui.theme.ThemeSeed
import app.flyrecorder.ui.theme.isAppDark
import app.flyrecorder.ui.theme.rememberAirlineSeed

/** Settings → Appearance (Figma 82:1427): theme colour, light/dark, airline colours, surfaces. */
@Composable
fun AppearanceScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val prefs = LocalPrefs.current
    val c = MaterialTheme.colorScheme
    val next by viewModel.nextFlight.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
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
            Text(stringResource(R.string.settings_appearance), style = MaterialTheme.typography.headlineSmall, color = c.onSurface)
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            Header(R.string.appearance_theme_colour)
            Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainer).padding(12.dp)) {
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

            Header(R.string.airline_colours)
            Column(Modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainer).padding(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        AirlineColourMode.Off to R.string.airline_off,
                        AirlineColourMode.FlightPages to R.string.airline_flight_pages,
                        AirlineColourMode.WholeApp to R.string.airline_whole_app,
                    ).forEachIndexed { i, (mode, label) ->
                        Segment(stringResource(label), null, prefs.airlineColours == mode, i, Modifier.weight(1f)) {
                            viewModel.setAirlineColours(mode)
                        }
                    }
                }
                AirlinePreview(next, Modifier.padding(top = 12.dp))
                Row(
                    Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp).offset(y = 1.dp))
                    Text(
                        stringResource(
                            when (prefs.airlineColours) {
                                AirlineColourMode.Off -> R.string.airline_note_off
                                AirlineColourMode.FlightPages -> R.string.airline_note_flight_pages
                                AirlineColourMode.WholeApp -> R.string.airline_note_whole_app
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
            }

            Header(R.string.surfaces)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SurfaceChoice(SurfaceStyle.Solid, prefs.surfaces == SurfaceStyle.Solid, Modifier.weight(1f)) { viewModel.setSurfaces(SurfaceStyle.Solid) }
                SurfaceChoice(SurfaceStyle.Frosted, prefs.surfaces == SurfaceStyle.Frosted, Modifier.weight(1f)) { viewModel.setSurfaces(SurfaceStyle.Frosted) }
            }
            val reason = solidReason(prefs.surfaces, LocalSurfaceConditions.current)
            Row(
                Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.surfaces_note), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    if (reason != null) {
                        Text(
                            stringResource(
                                when (reason) {
                                    SolidReason.BatterySaver -> R.string.surfaces_solid_now_battery
                                    SolidReason.HighContrast -> R.string.surfaces_solid_now_contrast
                                    SolidReason.Unsupported -> R.string.surfaces_solid_unsupported
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/** One of the two Surfaces cards (Figma 82:1512): a little page with a bar and a nav pill, then a radio and label. */
@Composable
private fun SurfaceChoice(style: SurfaceStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .clip(shape)
            .background(c.surfaceContainer)
            .then(if (selected) Modifier.border(2.dp, c.primary, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SurfacePreview(frosted = style == SurfaceStyle.Frosted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) c.primary else c.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(if (style == SurfaceStyle.Frosted) R.string.surfaces_frosted else R.string.surfaces_solid),
                style = MaterialTheme.typography.titleSmall,
                color = c.onSurface,
            )
        }
    }
}

/** Colour blobs and text lines under a top bar and a nav pill; the Frosted one really blurs them. */
@Composable
private fun SurfacePreview(frosted: Boolean) {
    val c = MaterialTheme.colorScheme
    val haze = rememberHazeState()
    val glass = remember(c) {
        HazeBlurStyle {
            blurRadius(14.dp)
            noiseFactor(0f)
            backgroundColor(c.surfaceContainerHigh)
            colorEffects(listOf(HazeColorEffect.tint(c.surfaceContainer.copy(alpha = GlassRole.Top.alpha))))
            fallbackColorEffect(HazeColorEffect.tint(c.surfaceContainer))
        }
    }
    Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh)) {
        Box(Modifier.fillMaxSize().then(if (frosted) Modifier.hazeSource(haze) else Modifier)) {
            Blob(c.primary, x = -10, y = -24, size = 90)
            Blob(c.tertiaryContainer, x = 70, y = 50, size = 80)
            Blob(c.primaryContainer, x = 20, y = 70, size = 70)
            Blob(c.tertiaryContainer, x = 60, y = -28, size = 60)
            listOf(40 to 120, 56 to 96, 72 to 72).forEach { (y, w) ->
                Box(Modifier.offset(14.dp, y.dp).size(w.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(c.onSurface))
            }
        }
        val glassOr = { solid: androidx.compose.ui.graphics.Color, shape: androidx.compose.ui.graphics.Shape ->
            if (frosted) Modifier.clip(shape).hazeBlur(HazeInput.Sources(haze), glass) else Modifier.clip(shape).background(solid)
        }
        Row(
            Modifier.size(82.dp, 34.dp).then(glassOr(c.surfaceContainerHigh, RectangleShape)).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(14.dp))
            Box(Modifier.size(50.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(c.onSurface))
        }
        val pill = RoundedCornerShape(13.dp)
        Box(
            Modifier
                .offset(35.dp, 86.dp)
                .size(90.dp, 26.dp)
                .then(glassOr(c.surfaceContainer, pill))
                .then(if (frosted) Modifier.border(1.dp, c.outlineVariant, pill) else Modifier),
        )
    }
}

@Composable
private fun Blob(color: androidx.compose.ui.graphics.Color, x: Int, y: Int, size: Int) {
    Box(Modifier.offset(x.dp, y.dp).size(size.dp).clip(CircleShape).background(color))
}

@Composable
private fun Header(res: Int) = SectionHeader(stringResource(res), Modifier.offset(x = (-16).dp), top = 20.dp)

/** The next flight's airline and the four colours it would bring (or why it keeps the theme). */
@Composable
private fun AirlinePreview(next: FlightEntity?, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val code = next?.airlineIata
    val seed = rememberAirlineSeed(code)
    val scheme = seed?.let { AirlineScheme.generate(it, isAppDark()).colors }
    Row(
        modifier.fillMaxWidth().clip(Shapes.Card).background(c.surfaceContainerLowest).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (code != null) {
            AirlineMark(
                code,
                size = 36.dp,
                container = scheme?.primaryContainer ?: c.primaryContainer,
                content = scheme?.onPrimaryContainer ?: c.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (code != null) Airlines.name(code) else stringResource(R.string.airline_no_next),
                style = MaterialTheme.typography.bodyLarge,
                color = c.onSurface,
            )
            Text(
                when {
                    next == null -> stringResource(R.string.airline_no_next_sub)
                    scheme == null -> stringResource(R.string.airline_grey_brand)
                    else -> stringResource(R.string.airline_next_flight, next.flightCode)
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
        }
        if (scheme != null) {
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                listOf(scheme.primary, scheme.primaryContainer, scheme.tertiary, scheme.tertiaryContainer).forEach { color ->
                    Box(Modifier.size(22.dp).clip(CircleShape).background(c.surfaceContainerLowest).padding(2.dp).clip(CircleShape).background(color))
                }
            }
        }
    }
}
