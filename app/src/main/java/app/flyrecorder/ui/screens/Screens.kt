package app.flyrecorder.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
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
import app.flyrecorder.ui.components.FlightStatus
import app.flyrecorder.ui.components.StatusBadge
import app.flyrecorder.ui.theme.FlyTheme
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
fun FlightsScreen(onOpenSettings: () -> Unit) {
    Page(
        title = stringResource(R.string.nav_flights),
        subtitle = stringResource(R.string.flights_empty_subtitle),
        trailing = Icons.Rounded.Settings to onOpenSettings,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(Shapes.Card)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("SYD → MEL", style = FlyTheme.numeric.large, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(R.string.flights_empty_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlightStatus.entries.forEach { StatusBadge(it) }
            }
        }
        Spacer(Modifier.height(8.dp))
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
fun AddFlightScreen(onClose: () -> Unit) = Page(
    title = stringResource(R.string.add_flight_prompt),
    leading = Icons.Rounded.Close to onClose,
) {
    PlaceholderCard(stringResource(R.string.coming_soon))
}

@Composable
fun SettingsScreen(onBack: () -> Unit) = Page(
    title = stringResource(R.string.settings),
    leading = Icons.AutoMirrored.Rounded.ArrowBack to onBack,
) {
    PlaceholderCard(stringResource(R.string.coming_soon))
}
