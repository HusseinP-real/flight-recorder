package app.flyrecorder.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AirplaneTicket
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.SyncAlt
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flyrecorder.R
import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airports
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.home.formatDuration
import java.util.Locale

/** Page title for a kind, e.g. "Airlines". */
@Composable
fun kindTitle(kind: StatsKind): String = stringResource(
    when (kind) {
        StatsKind.Airports -> R.string.stats_airports
        StatsKind.Airlines -> R.string.stats_airlines
        StatsKind.Routes -> R.string.stats_routes
        StatsKind.Countries -> R.string.stats_countries
        StatsKind.Aircraft -> R.string.stats_top_aircraft
    },
)

fun kindIcon(kind: StatsKind): ImageVector = when (kind) {
    StatsKind.Airports -> Icons.Rounded.Place
    StatsKind.Airlines -> Icons.Rounded.AirplaneTicket
    StatsKind.Routes -> Icons.Rounded.SyncAlt
    StatsKind.Countries -> Icons.Rounded.Flag
    StatsKind.Aircraft -> Icons.Rounded.Flight
}

fun countryName(code: String): String = Locale("", code).displayCountry.ifEmpty { code }

/** Display name of one airport, airline, route, country or aircraft type. */
fun itemTitle(kind: StatsKind, key: String, label: String = key): String = when (kind) {
    StatsKind.Airports -> Airports[key]?.city ?: key
    StatsKind.Airlines -> Airlines.name(key)
    StatsKind.Routes -> key.split('-').let { if (it.size == 2) "${it[0]} ⇄ ${it[1]}" else key }
    StatsKind.Countries -> countryName(key)
    StatsKind.Aircraft -> label
}

/** Second line under the title on a detail page, or null. */
fun itemSubtitle(kind: StatsKind, key: String): String? = when (kind) {
    StatsKind.Airports -> Airports[key]?.let { "$key · ${it.name}" } ?: key
    StatsKind.Airlines -> key
    StatsKind.Routes -> key.split('-').takeIf { it.size == 2 }?.let { (a, b) -> "${Airports[a]?.city ?: a} ⇄ ${Airports[b]?.city ?: b}" }
    StatsKind.Countries -> key
    StatsKind.Aircraft -> null
}

@Composable
fun yearLabel(year: StatsYear): String = year.year?.toString() ?: stringResource(R.string.stats_all_time)

/** Leading mark for a row: the airline logo, or a code / icon badge. */
@Composable
fun ItemMark(kind: StatsKind, key: String, size: Dp = 40.dp, container: Color = MaterialTheme.colorScheme.primaryContainer) {
    val c = MaterialTheme.colorScheme
    when (kind) {
        StatsKind.Airlines -> AirlineMark(key, size = size, container = container)
        StatsKind.Airports, StatsKind.Countries -> AirlineMark(key, size = size, container = container, showLogo = false)
        else -> Box(Modifier.size(size).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
            Icon(kindIcon(kind), contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** "3 flights · 2,140 km · 4h 05m". */
@Composable
fun rowMeta(row: BreakdownRow): String = listOf(
    pluralStringResource(R.plurals.flight_count, row.flights, row.flights),
    formatDistance(row.km),
    formatDuration(row.inAir),
).joinToString(" · ")

/** Section title with an optional "See all" action. */
@Composable
fun StatsSectionHeader(title: String, modifier: Modifier = Modifier, meta: String? = null, onSeeAll: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.primary, modifier = Modifier.weight(1f))
        if (meta != null) Text(meta, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
        if (onSeeAll != null) {
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onSeeAll).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.stats_see_all), style = MaterialTheme.typography.labelLarge, color = c.primary)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Thin progress bar, [fraction] 0..1. */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "share")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(color.copy(alpha = 0.15f))) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** Several shares side by side in one bar, e.g. airlines by flights. */
@Composable
fun StackedBar(parts: List<Pair<Int, Color>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        parts.filter { it.first > 0 }.forEach { (n, color) ->
            Box(Modifier.weight(n.toFloat()).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

/** Colours for shares, strongest first. */
@Composable
fun sharePalette(): List<Color> {
    val c = MaterialTheme.colorScheme
    return listOf(c.primary, c.tertiary, c.secondary, c.outline)
}

@Composable
fun StatsTopBar(title: String, subtitle: String?, onBack: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = c.surfaceContainerHigh, contentColor = c.onSurfaceVariant),
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = app.flyrecorder.ui.components.chromeVariantColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Value over label, used for the headline numbers on hero cards. */
@Composable
fun Kpi(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = app.flyrecorder.ui.theme.FlyTheme.numeric.medium, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}
