package app.flyrecorder.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.FlightLand
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.flyrecorder.R
import app.flyrecorder.ui.theme.FlyTheme

enum class FlightStatus(@StringRes val label: Int, val icon: ImageVector) {
    Scheduled(R.string.status_scheduled, Icons.Rounded.Event),
    OnTime(R.string.status_on_time, Icons.Rounded.CheckCircle),
    Delayed(R.string.status_delayed, Icons.Rounded.Schedule),
    Boarding(R.string.status_boarding, Icons.Rounded.MeetingRoom),
    EnRoute(R.string.status_en_route, Icons.Rounded.Flight),
    Landed(R.string.status_landed, Icons.Rounded.FlightLand),
    Cancelled(R.string.status_cancelled, Icons.Rounded.Cancel),
}

/** Status badge: colour is always paired with an icon and a label. */
@Composable
fun StatusBadge(status: FlightStatus, modifier: Modifier = Modifier, label: String? = null) {
    val c = MaterialTheme.colorScheme
    val s = FlyTheme.status
    val (bg: Color, fg: Color) = when (status) {
        FlightStatus.Scheduled -> c.surfaceContainerHigh to c.onSurfaceVariant
        FlightStatus.OnTime -> s.onTimeContainer to s.onTimeOnContainer
        FlightStatus.Delayed -> s.delayedContainer to s.delayedOnContainer
        FlightStatus.Boarding -> c.primary to c.onPrimary
        FlightStatus.EnRoute -> c.primaryContainer to c.onPrimaryContainer
        FlightStatus.Landed -> c.surfaceContainerHighest to c.onSurfaceVariant
        FlightStatus.Cancelled -> c.errorContainer to c.onErrorContainer
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(status.icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Text(label ?: stringResource(status.label), style = MaterialTheme.typography.labelMedium, color = fg)
    }
}
