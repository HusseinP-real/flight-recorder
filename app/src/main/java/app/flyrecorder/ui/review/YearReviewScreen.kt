@file:OptIn(ExperimentalLayoutApi::class)

package app.flyrecorder.ui.review

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airports
import app.flyrecorder.data.CountryShapes
import app.flyrecorder.data.timeSkeleton
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.components.AirlineMark
import app.flyrecorder.ui.distanceUnitLabel
import app.flyrecorder.ui.formatDistance
import app.flyrecorder.ui.formatDistanceNumber
import app.flyrecorder.ui.home.formatDuration
import app.flyrecorder.ui.share.ShareImage
import app.flyrecorder.ui.share.capture
import app.flyrecorder.ui.stats.EARTH_CIRCUMFERENCE_KM
import app.flyrecorder.ui.theme.BrandFontFamily
import app.flyrecorder.ui.theme.Shapes
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.roundToInt

private enum class ReviewPage { Cover, Distance, Time, Places, Airline, Rhythm, Share }

/** Background, text and accent colour of one story page (Material 3 Expressive colour blocks). */
private data class PageColors(val bg: Color, val on: Color, val accent: Color)

@Composable
fun YearReviewScreen(year: Int, onClose: () -> Unit, viewModel: YearReviewViewModel = viewModel(factory = YearReviewViewModel.factory(year))) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    val review = state.review
    if (review == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary))
        if (!state.loading) LaunchedEffect(Unit) { onClose() }
        return
    }
    ReviewStory(review, countries, onClose)
}

@Composable
private fun ReviewStory(review: YearReview, shapes: CountryShapes?, onClose: () -> Unit) {
    val pages = remember(review) { ReviewPage.entries.filter { it != ReviewPage.Airline || review.topAirline != null } }
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    fun colors(page: ReviewPage) = when (page) {
        ReviewPage.Cover -> PageColors(c.primary, c.onPrimary, c.tertiaryContainer)
        ReviewPage.Distance, ReviewPage.Rhythm -> PageColors(c.primaryContainer, c.onPrimaryContainer, c.primary)
        ReviewPage.Time -> PageColors(c.tertiaryContainer, c.onTertiaryContainer, c.tertiary)
        ReviewPage.Airline -> PageColors(c.secondaryContainer, c.onSecondaryContainer, c.primary)
        ReviewPage.Places, ReviewPage.Share -> PageColors(c.surface, c.onSurface, c.primary)
    }
    val current = colors(pages[pager.currentPage])
    StatusBarIcons(light = current.bg.luminance() > 0.5f)

    Box(
        Modifier
            .fillMaxSize()
            .background(current.bg)
            .pointerInput(pages.size) {
                detectTapGestures { pos ->
                    val target = if (pos.x < size.width * 0.3f) pager.currentPage - 1 else pager.currentPage + 1
                    if (target in pages.indices) scope.launch { pager.animateScrollToPage(target) }
                }
            },
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
            val page = pages[i]
            val pc = colors(page)
            Box(Modifier.fillMaxSize().background(pc.bg)) {
                when (page) {
                    ReviewPage.Cover -> CoverPage(review, shapes, pc)
                    ReviewPage.Distance -> DistancePage(review, pc)
                    ReviewPage.Time -> TimePage(review, shapes, pc)
                    ReviewPage.Places -> PlacesPage(review, shapes, pc)
                    ReviewPage.Airline -> AirlinePage(review, pc)
                    ReviewPage.Rhythm -> RhythmPage(review, pc)
                    ReviewPage.Share -> SharePage(review, shapes, pc)
                }
            }
        }
        Chrome(review.year, pager.currentPage, pages.size, current.on, onClose)
    }
}

// --- Shared bits

@Composable
private fun StatusBarIcons(light: Boolean) {
    val view = LocalView.current
    val window = remember(view) { view.context.findActivity()?.window }
    DisposableEffect(window, light) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = light
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun Chrome(year: Int, page: Int, count: Int, on: Color, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(count) { i ->
                Box(Modifier.weight(1f).height(3.dp).clip(Shapes.Pill).background(on.copy(alpha = if (i <= page) 0.95f else 0.25f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Flight, contentDescription = null, tint = on, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.review_header, year).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = on.copy(alpha = 0.8f),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close), tint = on) }
        }
    }
}

private fun big(size: TextUnit, weight: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = BrandFontFamily,
    fontSize = size,
    lineHeight = size * 1.08f,
    fontWeight = weight,
    letterSpacing = (-0.04).em,
    fontFeatureSettings = "tnum",
)

/** Page body: content sits at the bottom, under the chrome, with room for the system bars. */
@Composable
private fun PageBody(top: Dp = 96.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = top, bottom = 32.dp),
        verticalArrangement = Arrangement.Bottom,
        content = content,
    )
}

@Composable
private fun Label(icon: ImageVector, text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun ValueWithUnit(value: String, unit: String, size: TextUnit, color: Color, unitColor: Color) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, style = big(size), color = color, modifier = Modifier.alignByBaseline())
        Spacer(Modifier.width(6.dp))
        Text(unit, style = MaterialTheme.typography.headlineSmall, color = unitColor, modifier = Modifier.alignByBaseline())
    }
}

@Composable
private fun mapColorsOnLight(): RouteMapColors {
    val c = MaterialTheme.colorScheme
    return RouteMapColors(land = c.surfaceContainerHigh, visited = c.primary.copy(alpha = 0.34f), route = c.primary, dot = c.onSurface, dotRing = c.surface)
}

@Composable
private fun mapColorsOnPrimary(): RouteMapColors {
    val c = MaterialTheme.colorScheme
    return RouteMapColors(land = c.onPrimary.copy(alpha = 0.13f), visited = c.onPrimary.copy(alpha = 0.32f), route = c.tertiaryContainer, dot = c.onPrimary, dotRing = c.primary)
}

/** Fades the edge of a full-bleed map into the page colour. */
@Composable
private fun BoxScope.Fade(color: Color, height: Dp, top: Boolean) {
    Box(
        Modifier
            .align(if (top) Alignment.TopCenter else Alignment.BottomCenter)
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(if (top) listOf(color, Color.Transparent) else listOf(Color.Transparent, color))),
    )
}

private fun Double.format(decimals: Int): String =
    NumberFormat.getNumberInstance().apply { minimumFractionDigits = decimals; maximumFractionDigits = decimals }.format(this)

@Composable
private fun flightsText(n: Int) = pluralStringResource(R.plurals.review_n_flights, n, n)

// --- Pages

@Composable
private fun CoverPage(r: YearReview, shapes: CountryShapes?, pc: PageColors) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.66f)) {
            RouteMap(
                shapes, r.routes, r.countries.toSet(), mapColorsOnPrimary(),
                Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp),
                padding = 36.dp,
            )
            Fade(pc.bg, 140.dp, top = false)
        }
        PageBody {
            Text(r.year.toString(), style = big(140.sp), color = pc.on, maxLines = 1)
            Text(stringResource(R.string.review_cover_title), style = MaterialTheme.typography.headlineMedium, color = pc.on)
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                CoverFact(r.flights.toString(), stringResource(R.string.review_label_flights), pc)
                CoverFact(formatDistanceNumber(r.km), distanceUnitLabel(), pc)
                CoverFact(r.airports.size.toString(), stringResource(R.string.review_label_airports), pc)
            }
            Row(Modifier.padding(top = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_tap_to_start), style = MaterialTheme.typography.labelLarge, color = pc.on.copy(alpha = 0.8f))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = pc.on.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun CoverFact(value: String, label: String, pc: PageColors) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = pc.accent)
        Text(label, style = MaterialTheme.typography.labelMedium, color = pc.on.copy(alpha = 0.8f))
    }
}

@Composable
private fun DistancePage(r: YearReview, pc: PageColors) {
    val c = MaterialTheme.colorScheme
    PageBody {
        Box(Modifier.fillMaxWidth().padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 18.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(c.surfaceContainerLowest, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    val sweep = 360f * (r.aroundEarth % 1.0).toFloat().let { if (r.aroundEarth >= 1 && it == 0f) 1f else it }
                    drawArc(pc.accent, -90f, sweep.coerceAtLeast(2f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = pc.accent, modifier = Modifier.size(36.dp))
                    Text(stringResource(R.string.review_laps, r.aroundEarth.format(2)), style = big(56.sp), color = pc.on)
                    Text(stringResource(R.string.review_around_earth), style = MaterialTheme.typography.titleMedium, color = pc.on.copy(alpha = 0.8f))
                }
            }
        }
        Text(stringResource(R.string.review_you_flew), style = MaterialTheme.typography.headlineSmall, color = pc.on.copy(alpha = 0.8f))
        ValueWithUnit(formatDistanceNumber(r.km), distanceUnitLabel(), 88.sp, pc.on, pc.accent)
        val laps = r.aroundEarth.toInt()
        Text(
            if (laps == 0) stringResource(R.string.review_lap_short, formatDistance((EARTH_CIRCUMFERENCE_KM - r.km).roundToInt()))
            else pluralStringResource(R.plurals.review_laps_over, laps, laps),
            style = MaterialTheme.typography.bodyLarge,
            color = pc.on.copy(alpha = 0.8f),
        )
        Row(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, contentDescription = null, tint = pc.on.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.review_moon, NumberFormat.getPercentInstance().format(r.toMoon)),
                style = MaterialTheme.typography.labelLarge,
                color = pc.on,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = pc.on.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(Shapes.Pill).background(c.surfaceContainerLowest)) {
            Box(Modifier.fillMaxWidth(r.toMoon.toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(Shapes.Pill).background(pc.accent))
        }
    }
}

@Composable
private fun TimePage(r: YearReview, shapes: CountryShapes?, pc: PageColors) {
    val c = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    PageBody {
        Text(stringResource(R.string.review_time_title), style = MaterialTheme.typography.headlineSmall, color = pc.on.copy(alpha = 0.8f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(r.inAir.toHours().toString(), style = big(104.sp), color = pc.on, modifier = Modifier.alignByBaseline())
            Text(stringResource(R.string.review_hours) + " ", style = MaterialTheme.typography.headlineMedium, color = pc.accent, modifier = Modifier.alignByBaseline())
            Text(r.inAir.toMinutesPart().toString(), style = big(104.sp), color = pc.on, modifier = Modifier.alignByBaseline())
            Text(stringResource(R.string.review_minutes), style = MaterialTheme.typography.headlineMedium, color = pc.accent, modifier = Modifier.alignByBaseline())
        }
        Text(stringResource(R.string.review_days, r.days.format(1)), style = MaterialTheme.typography.titleLarge, color = pc.on)
        Spacer(Modifier.height(28.dp))
        val l = r.longest
        Column(Modifier.fillMaxWidth().clip(Shapes.Hero).background(c.surfaceContainerLowest)) {
            RouteMap(
                shapes, listOf(ReviewRoute(l.fromIata, l.toIata, 2, l.km)), setOfNotNull(Airports[l.fromIata]?.countryCode, Airports[l.toIata]?.countryCode),
                mapColorsOnLight(), Modifier.fillMaxWidth().height(200.dp), padding = 28.dp,
            )
            Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 22.dp)) {
                Label(Icons.Rounded.NorthEast, stringResource(R.string.review_longest), c.primary)
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.fromIata, style = big(40.sp, FontWeight.SemiBold), color = c.onSurface)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp))
                    Text(l.toIata, style = big(40.sp, FontWeight.SemiBold), color = c.onSurface)
                }
                Text(
                    listOf(
                        "${Airlines.name(l.airlineIata)} ${l.airlineIata}${l.flightNumber}",
                        l.date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)),
                        formatDuration(l.duration),
                        formatDistance(l.km),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlacesPage(r: YearReview, shapes: CountryShapes?, pc: PageColors) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.6f)) {
            RouteMap(shapes, r.routes, r.countries.toSet(), mapColorsOnLight(), Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp), padding = 32.dp)
            Fade(pc.bg, 120.dp, top = false)
        }
        PageBody {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column {
                    Text(r.airports.size.toString(), style = big(88.sp), color = pc.on)
                    Text(stringResource(R.string.review_label_airports), style = MaterialTheme.typography.titleMedium, color = pc.on.copy(alpha = 0.8f))
                }
                Column {
                    Text(r.countries.size.toString(), style = big(88.sp), color = pc.on)
                    Text(stringResource(R.string.review_label_countries), style = MaterialTheme.typography.titleMedium, color = pc.on.copy(alpha = 0.8f))
                }
            }
            if (r.newAirports.isNotEmpty()) {
                Label(
                    Icons.Rounded.NewReleases,
                    pluralStringResource(R.plurals.review_new_airports, r.newAirports.size, r.newAirports.size),
                    pc.accent,
                    Modifier.padding(top = 24.dp, bottom = 10.dp),
                )
                val chipColors = listOf(c.primaryContainer to c.onPrimaryContainer, c.tertiaryContainer to c.onTertiaryContainer, c.secondaryContainer to c.onSecondaryContainer)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxLines = 3) {
                    r.newAirports.forEachIndexed { i, code ->
                        val (bg, fg) = chipColors[i % chipColors.size]
                        Row(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(code, style = MaterialTheme.typography.titleSmall, color = fg)
                            Airports[code]?.city?.let {
                                Spacer(Modifier.width(6.dp))
                                Text(it, style = MaterialTheme.typography.bodySmall, color = fg, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AirlinePage(r: YearReview, pc: PageColors) {
    val c = MaterialTheme.colorScheme
    val top = r.topAirline ?: return
    PageBody {
        Text(stringResource(R.string.review_airline_title), style = MaterialTheme.typography.headlineSmall, color = pc.on.copy(alpha = 0.8f))
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AirlineMark(top.key, size = 64.dp)
            Spacer(Modifier.width(16.dp))
            Text(Airlines.name(top.key), style = big(if (Airlines.name(top.key).length > 10) 48.sp else 72.sp), color = pc.on, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(stringResource(R.string.review_airline_share, top.flights, r.flights), style = MaterialTheme.typography.titleLarge, color = pc.on)
        // One dot per flight (up to 30; more than that, each dot is a share of the year).
        val dots = r.flights.coerceAtMost(30)
        val filled = (dots * top.flights.toDouble() / r.flights).roundToInt().coerceIn(1, dots)
        FlowRow(Modifier.padding(top = 16.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(dots) { i -> Box(Modifier.size(if (dots > 18) 36.dp else 48.dp).clip(CircleShape).background(if (i < filled) pc.accent else c.surfaceContainerLowest)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            r.topRoute?.let { route ->
                FavouriteTile(Icons.Rounded.SyncAlt, stringResource(R.string.review_top_route), "${route.a} ⇄ ${route.b}", flightsText(route.flights), Modifier.weight(1f))
            }
            r.topAircraft?.let { ac ->
                FavouriteTile(Icons.Rounded.Flight, stringResource(R.string.review_top_aircraft), ac.label, flightsText(ac.flights), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FavouriteTile(icon: ImageVector, label: String, value: String, meta: String, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier.clip(Shapes.Card).background(c.surfaceContainerLowest).padding(18.dp)) {
        Icon(icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(14.dp))
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(meta, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun RhythmPage(r: YearReview, pc: PageColors) {
    val c = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    val clock = LocalPrefs.current.clock
    PageBody {
        Text(stringResource(R.string.review_busiest_title), style = MaterialTheme.typography.headlineSmall, color = pc.on.copy(alpha = 0.8f))
        Text(Month.of(r.busiest.month).getDisplayName(DateTextStyle.FULL_STANDALONE, locale), style = big(96.sp), color = pc.on, maxLines = 1)
        Text("${flightsText(r.busiest.flights)} · ${formatDistance(r.busiest.km)}", style = MaterialTheme.typography.titleMedium, color = pc.on)
        val max = r.monthKm.max().coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().height(220.dp).padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            r.monthKm.forEachIndexed { i, km ->
                val color = if (i + 1 == r.busiest.month) pc.accent else c.surfaceContainerLowest
                Box(Modifier.weight(1f).fillMaxHeight((km.toFloat() / max).coerceAtLeast(0.03f)).clip(RoundedCornerShape(8.dp)).background(color))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in 1..12) {
                Text(
                    Month.of(m).getDisplayName(DateTextStyle.NARROW_STANDALONE, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (m == r.busiest.month) pc.accent else pc.on.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val time = r.earliest.time.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, clock.timeSkeleton()), locale))
            FactCard(Icons.Rounded.WbTwilight, time, stringResource(R.string.review_earliest, r.earliest.fromIata, r.earliest.toIata), Modifier.weight(1f))
            if (r.overnight > 0) FactCard(Icons.Rounded.Bedtime, r.overnight.toString(), stringResource(R.string.review_overnight), Modifier.weight(1f))
        }
    }
}

@Composable
private fun FactCard(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(c.surfaceContainerLowest).padding(16.dp)) {
        Icon(icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = c.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun SharePage(r: YearReview, shapes: CountryShapes?, pc: PageColors) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val fileName = "flyRecorder-${r.year}-in-review"
    PageBody {
        Text(stringResource(R.string.review_end_title, r.year), style = MaterialTheme.typography.headlineSmall, color = pc.on)
        Spacer(Modifier.height(16.dp))
        // The picture includes a margin of page colour: rounded corners on a transparent PNG turn
        // black in apps that convert pictures to JPEG.
        Box(
            Modifier
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .background(pc.bg)
                .padding(4.dp),
        ) { ShareCard(r, shapes) }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(stringResource(R.string.review_share), Icons.Rounded.Share, c.primary, c.onPrimary, Modifier.weight(1f)) {
                scope.launch { context.startActivity(ShareImage.shareIntent(ShareImage.cacheUri(context, layer.capture(), fileName))) }
            }
            PillButton(stringResource(R.string.review_save), Icons.Rounded.Download, c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f)) {
                scope.launch {
                    val ok = ShareImage.saveToPhotos(context, layer.capture(), fileName + "-" + System.currentTimeMillis())
                    Toast.makeText(context, if (ok) R.string.share_saved else R.string.share_save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun ShareCard(r: YearReview, shapes: CountryShapes?) {
    val c = MaterialTheme.colorScheme
    val on = c.onPrimary
    Column(Modifier.fillMaxWidth().clip(Shapes.Hero).background(c.primary)) {
        RouteMap(shapes, r.routes, r.countries.toSet(), mapColorsOnPrimary(), Modifier.fillMaxWidth().aspectRatio(1.7f), padding = 24.dp, routeWidth = 2.dp)
        Column(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatDistanceNumber(r.km), style = big(52.sp), color = on, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.review_card_unit, distanceUnitLabel(), r.year), style = MaterialTheme.typography.titleMedium, color = c.tertiaryContainer, modifier = Modifier.alignByBaseline())
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                for ((value, label) in listOf(
                    r.flights.toString() to stringResource(R.string.review_label_flights),
                    "${r.inAir.toHours()}${stringResource(R.string.review_hours)}" to stringResource(R.string.review_label_in_air),
                    r.airports.size.toString() to stringResource(R.string.review_label_airports),
                    r.countries.size.toString() to stringResource(R.string.review_label_countries),
                )) {
                    Column(Modifier.weight(1f)) {
                        Text(value, style = MaterialTheme.typography.titleLarge, color = on)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = on.copy(alpha = 0.78f), maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(r.topAirline?.let { Airlines.name(it.key) }, r.topRoute?.let { "${it.a} ⇄ ${it.b}" }, r.topAircraft?.label).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = on.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.Flight, contentDescription = null, tint = c.tertiaryContainer, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("flyRecorder", style = MaterialTheme.typography.labelMedium, color = on)
            }
        }
    }
}

@Composable
private fun PillButton(text: String, icon: ImageVector, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(56.dp).clip(Shapes.Pill).background(bg).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}
