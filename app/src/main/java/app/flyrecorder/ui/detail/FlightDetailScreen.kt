package app.flyrecorder.ui.detail

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.model.Cabin
import app.flyrecorder.model.TripPurpose
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.components.ListRow
import app.flyrecorder.ui.components.PolygonShape
import app.flyrecorder.ui.components.SectionHeader
import app.flyrecorder.ui.components.StatusBadge
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes

private val SoftBurstShape = PolygonShape(
    RoundedPolygon.star(numVerticesPerRadius = 10, innerRadius = 0.82f, rounding = CornerRounding(0.4f)),
)

@Composable
fun FlightDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: FlightDetailViewModel = viewModel(factory = FlightDetailViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val flight = state.flight
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.deleted.collect { onBack() } }
    if (confirmDelete && flight != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_flight_title, flight.flightCode)) },
            text = { Text(stringResource(R.string.delete_flight_body, flight.fromIata, flight.toIata, flight.dateLabel)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding(),
    ) {
        TopBar(flight, onBack, onEdit = { flight?.let { onEdit(it.id) } }, onDelete = { confirmDelete = true })
        when {
            state.loading -> Unit
            flight == null -> Text(
                stringResource(R.string.detail_not_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
            else -> DetailBody(flight)
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun TopBar(flight: FlightDetail?, onBack: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val shareText = flight?.let { shareText(it) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onBack)
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            if (flight != null) {
                Text(flight.flightCode, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(flight.dateLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (shareText != null) {
            RoundButton(Icons.Rounded.Share, stringResource(R.string.share)) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                context.startActivity(Intent.createChooser(send, null))
            }
        }
        if (flight != null) {
            RoundButton(Icons.Rounded.Edit, stringResource(R.string.edit), onEdit)
            RoundButton(Icons.Rounded.DeleteOutline, stringResource(R.string.delete), onDelete)
        }
    }
}

@Composable
private fun shareText(f: FlightDetail): String = stringResource(
    R.string.share_text,
    f.flightCode, f.fromIata, f.toIata, f.dateLabel,
    "${f.departureTime} ${f.departureZone}", "${f.arrivalTime} ${f.arrivalZone}",
)

@Composable
private fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) { Icon(icon, contentDescription = description) }
}

@Composable
private fun DetailBody(f: FlightDetail) {
    val c = MaterialTheme.colorScheme
    Hero(f, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))

    Row(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusBadge(f.status)
        Text(timingText(f.timing), style = MaterialTheme.typography.titleMedium, color = c.onSurface)
    }

    Timeline(f, Modifier.padding(horizontal = 16.dp))

    SectionHeader(stringResource(R.string.section_your_trip), top = 24.dp)
    val seatValue = listOfNotNull(f.seat, f.seatPosition?.let { stringResource(it.label) }).joinToString(" · ").ifEmpty { null }
    val trip = listOf(
        Triple(Icons.Rounded.AirlineSeatReclineNormal, R.string.row_seat, seatValue),
        Triple(Icons.Rounded.EventSeat, R.string.row_cabin, f.cabin?.let { stringResource(it.label) }),
        Triple(Icons.Rounded.Luggage, R.string.row_purpose, f.purpose?.let { stringResource(it.label) }),
        Triple(Icons.Rounded.ConfirmationNumber, R.string.row_booking_ref, f.bookingRef),
    )
    SegmentedRows(trip)

    SectionHeader(stringResource(R.string.section_aircraft), top = 24.dp)
    SegmentedRows(
        listOf(
            Triple(Icons.Rounded.Flight, R.string.row_type, f.aircraft),
            Triple(Icons.Rounded.Tag, R.string.row_registration, f.registration),
        ),
    )

    f.flownBefore?.let { FlownBeforeCallout(f.registration.orEmpty(), it, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) }
}

@Composable
private fun SegmentedRows(rows: List<Triple<ImageVector, Int, String?>>) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, (icon, label, value) ->
            ListRow(icon, stringResource(label), value, Shapes.segmented(i, rows.size))
        }
    }
}

@Composable
private fun timingText(t: Timing): String = when (t) {
    is Timing.Departs -> when (t.days) {
        0L -> stringResource(R.string.departs_today)
        1L -> stringResource(R.string.departs_tomorrow)
        else -> pluralStringResource(R.plurals.departs_in_days, t.days.toInt(), t.days.toInt())
    }
    Timing.InAir -> stringResource(R.string.in_the_air)
    is Timing.Flown -> stringResource(R.string.flown_on, t.date)
    is Timing.Cancelled -> stringResource(R.string.was_scheduled_for, t.date)
}

/** Route hero: primaryContainer card, soft-burst decoration, dotted arc with the plane at the apex. */
@Composable
private fun Hero(f: FlightDetail, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val ink = c.onPrimaryContainer
    Box(
        modifier
            .fillMaxWidth()
            .height(232.dp)
            .clip(Shapes.Hero)
            .background(c.primaryContainer),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 90.dp, y = (-60).dp)
                .size(260.dp)
                .rotate(12f)
                .background(ink.copy(alpha = 0.07f), SoftBurstShape),
        )
        Canvas(Modifier.matchParentSize()) {
            val dot = 7.dp.toPx()
            val y = 152.dp.toPx()
            val start = Offset(54.dp.toPx(), y)
            val end = Offset(size.width - 54.dp.toPx(), y)
            val control = Offset(size.width / 2, 8.dp.toPx())
            val path = Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(control.x, control.y, end.x, end.y)
            }
            drawPath(
                path,
                color = ink,
                style = Stroke(
                    width = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, 9.dp.toPx())),
                ),
            )
            drawCircle(ink, dot, start)
            drawCircle(ink, dot, end)
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 58.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(44.dp).background(ink, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Flight, contentDescription = null, tint = c.primaryContainer, modifier = Modifier.size(24.dp).rotate(90f))
            }
            Text(
                stringResource(R.string.distance_duration, formatDistance(f.distanceKm), formatDuration(f.duration)),
                style = MaterialTheme.typography.titleSmall,
                color = ink,
            )
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 18.dp)) {
            Text(f.fromIata, style = FlyTheme.numeric.large, color = ink)
            Text(f.fromCity, style = MaterialTheme.typography.labelMedium, color = ink)
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 18.dp), horizontalAlignment = Alignment.End) {
            Text(f.toIata, style = FlyTheme.numeric.large, color = ink)
            Text(f.toCity, style = MaterialTheme.typography.labelMedium, color = ink)
        }
    }
}

@Composable
private fun Timeline(f: FlightDetail, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(Shapes.Card)
            .background(c.surfaceContainerLow)
            .padding(20.dp),
    ) {
        Stop(
            time = f.departureTime,
            zone = f.departureZone,
            filled = true,
            label = stringResource(R.string.label_departure),
            place = "${f.fromIata} · ${f.fromAirport}",
            chips = listOf(R.string.tile_terminal to f.departureTerminal, R.string.tile_gate to f.gate),
        )
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(64.dp + 16.dp + 5.5.dp))
            Box(Modifier.width(3.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(c.outlineVariant))
            Spacer(Modifier.width(5.5.dp + 16.dp))
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                listOfNotNull(stringResource(R.string.leg_in_air, formatDuration(f.duration)), f.aircraft).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Stop(
            time = f.arrivalTime,
            zone = f.arrivalZone,
            filled = false,
            label = stringResource(R.string.label_arrival),
            place = "${f.toIata} · ${f.toAirport}",
            chips = listOf(R.string.tile_terminal to f.arrivalTerminal, R.string.chip_baggage to f.baggageBelt),
        )
    }
}

@Composable
private fun Stop(time: String, zone: String, filled: Boolean, label: String, place: String, chips: List<Pair<Int, String?>>) {
    val c = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // 12-hour times: the clock digits stay big; "AM"/"上午" moves to the small line with the zone.
        val digits = Regex("\\d{1,2}[:.]\\d{2}").find(time)?.value ?: time
        val marker = time.replace(digits, "").trim()
        Column(Modifier.width(64.dp)) {
            Text(digits, style = FlyTheme.numeric.medium, color = c.onSurface, maxLines = 1, softWrap = false)
            Text(
                if (marker.isEmpty()) zone else "$marker · $zone",
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Canvas(Modifier.padding(top = 6.dp).size(14.dp)) {
            val stroke = 3.dp.toPx()
            if (filled) drawCircle(c.primary) else drawCircle(c.primary, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.primary)
            Text(place, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { (name, value) ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(stringResource(name), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                        Text(value ?: "—", style = FlyTheme.numeric.small, color = c.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlownBeforeCallout(registration: String, info: FlownBefore, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(c.tertiaryContainer)
            .padding(start = 16.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AirlineMark("${info.times}×", container = c.tertiary.copy(alpha = 0.18f), content = c.onTertiaryContainer, showLogo = false)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.flown_before_title, registration), style = MaterialTheme.typography.titleSmall, color = c.onTertiaryContainer)
            Text(
                pluralStringResource(R.plurals.flown_before_body, info.times, info.times, info.lastDate, info.lastFrom, info.lastTo),
                style = MaterialTheme.typography.bodySmall,
                color = c.onTertiaryContainer,
            )
        }
    }
}

private val SeatPosition.label: Int
    get() = when (this) {
        SeatPosition.Window -> R.string.seat_window
        SeatPosition.Middle -> R.string.seat_middle
        SeatPosition.Aisle -> R.string.seat_aisle
    }

private val Cabin.label: Int
    get() = when (this) {
        Cabin.Economy -> R.string.cabin_economy
        Cabin.PremiumEconomy -> R.string.cabin_premium_economy
        Cabin.Business -> R.string.cabin_business
        Cabin.First -> R.string.cabin_first
    }

private val TripPurpose.label: Int
    get() = when (this) {
        TripPurpose.Leisure -> R.string.purpose_leisure
        TripPurpose.Business -> R.string.purpose_business
        TripPurpose.Other -> R.string.purpose_other
    }
