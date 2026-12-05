package app.flyrecorder.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.flyrecorder.R
import app.flyrecorder.ui.components.ListRow
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.theme.Shapes

/** Shared page layout: status-bar inset, optional leading action, large title, scrolling body. */
@Composable
private fun Page(
    title: String,
    subtitle: String? = null,
    leading: Pair<ImageVector, () -> Unit>? = null,
    trailing: Pair<ImageVector, () -> Unit>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = 140.dp),
    ) {
        if (leading != null) {
            Row(Modifier.padding(start = 12.dp, top = 8.dp)) { RoundIconButton(leading.first, leading.second) }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (trailing != null) RoundIconButton(trailing.first, trailing.second)
        }
        Column(Modifier.padding(horizontal = 16.dp), content = content)
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) { Icon(icon, contentDescription = null) }
}

@Composable
private fun PlaceholderCard(text: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun StatsScreen() = Page(stringResource(R.string.nav_stats), stringResource(R.string.stats_subtitle)) {
    PlaceholderCard(stringResource(R.string.coming_soon))
}

@Composable
fun MapScreen() = Page(stringResource(R.string.nav_map)) {
    PlaceholderCard(stringResource(R.string.coming_soon))
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onImportFlighty: () -> Unit) = Page(
    title = stringResource(R.string.settings),
    leading = Icons.AutoMirrored.Rounded.ArrowBack to onBack,
) {
    SectionHeader(stringResource(R.string.data_section), Modifier.offset(x = (-16).dp), top = 8.dp)
    ListRow(
        icon = Icons.Rounded.FileDownload,
        label = stringResource(R.string.import_flighty),
        value = null,
        shape = Shapes.segmented(0, 1),
        modifier = Modifier.clip(Shapes.segmented(0, 1)).clickable(onClick = onImportFlighty),
        trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
    )
}
