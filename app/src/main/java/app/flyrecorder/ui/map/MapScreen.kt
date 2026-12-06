package app.flyrecorder.ui.map

import android.icu.text.CompactDecimalFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.flyrecorder.R
import app.flyrecorder.data.CountryShapes
import app.flyrecorder.data.LandMask
import app.flyrecorder.data.MapStyle
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.flyrecorder.ui.components.ChoiceChip
import app.flyrecorder.ui.LocalPrefs
import app.flyrecorder.ui.distanceUnitLabel
import app.flyrecorder.data.fromKm
import app.flyrecorder.ui.stats.StatsYear
import app.flyrecorder.ui.theme.FlyTheme
import app.flyrecorder.ui.theme.Shapes
import java.util.Locale
import kotlin.math.floor
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sqrt

/** Height of the stats sheet when collapsed; the map fits routes into the space above it. */
private val SheetPeek = 250.dp

/** The expanded sheet covers this share of the screen, leaving the top of the map visible. */
private const val SheetExpandedFraction = 0.68f
private val HeaderHeight = 132.dp

@Composable
fun MapScreen(viewModel: MapViewModel = viewModel(factory = MapViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val land by viewModel.land.collectAsStateWithLifecycle()
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    val style = LocalPrefs.current.mapStyle
    LaunchedEffect(style) { if (style == MapStyle.Countries) viewModel.loadCountriesIfNeeded() }
    MapContent(
        state,
        if (style == MapStyle.Countries) MapLand.Countries(countries) else MapLand.Dots(land),
        viewModel::select,
        onToggleStyle = { viewModel.setMapStyle(if (style == MapStyle.Dots) MapStyle.Countries else MapStyle.Dots) },
    )
}

/** What's drawn under the routes; null data while its asset is still loading. */
sealed interface MapLand {
    data class Dots(val mask: LandMask?) : MapLand
    data class Countries(val shapes: CountryShapes?) : MapLand
}

@Composable
fun MapContent(state: MapUiState, land: MapLand, onSelect: (StatsYear) -> Unit, onToggleStyle: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(Modifier.fillMaxSize().background(c.surface)) {
        val density = LocalDensity.current
        val projection = remember(state.centerLon) { MercatorProjection(state.centerLon) }
        val world = remember(state.airports, projection) { state.airports.map { projection.project(it.position) } }
        // The visible map area: below the header, above the sheet.
        val area = with(density) {
            val t = (top + HeaderHeight).toPx()
            val b = constraints.maxHeight - SheetPeek.toPx()
            Area(0f, t, constraints.maxWidth.toFloat(), b.coerceAtLeast(t + 1))
        }
        fun clamped(v: Viewport) = clampViewport(v, area.width.toDouble(), area.height.toDouble())
        fun fit() = clamped(
            if (world.isEmpty()) {
                Viewport(projection.project(LatLon(-25.0, 135.0)), area.width / 1.2)
            } else {
                fitViewport(world, area.width.toDouble(), area.height.toDouble(), with(density) { 48.dp.toPx().toDouble() }, minSpan = 0.25)
            },
        )
        var viewport by remember(world, area) { mutableStateOf(fit()) }
        fun zoom(factor: Double, focus: Offset = Offset(area.cx, area.cy)) {
            val v = viewport
            val newScale = (v.scale * factor)
                .coerceIn(minScale(area.width.toDouble(), area.height.toDouble()), area.width * 40.0)
            val k = 1 / v.scale - 1 / newScale
            viewport = clamped(Viewport(
                WorldPoint(v.center.x + (focus.x - area.cx) * k, v.center.y - (focus.y - area.cy) * k),
                newScale,
            ))
        }

        RouteCanvas(
            state = state,
            land = land,
            projection = projection,
            world = world,
            viewport = viewport,
            area = area,
            // Same keys as the viewport state: a new year makes a new state, and the gesture
            // handler must restart to move that one, not the one it captured before.
            modifier = Modifier.fillMaxSize().pointerInput(world, area) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val v = viewport
                    viewport = clamped(v.copy(center = WorldPoint(v.center.x - pan.x / v.scale, v.center.y + pan.y / v.scale)))
                    if (gestureZoom != 1f) zoom(gestureZoom.toDouble(), centroid)
                }
            },
        )

        // Header: title and year chips, on a scrim so dots don't run under the text.
        Column(
            Modifier
                .fillMaxWidth()
                .background(c.surface.copy(alpha = 0.92f))
                .padding(top = top),
        ) {
            Text(
                stringResource(R.string.nav_map),
                style = MaterialTheme.typography.headlineLarge,
                color = c.onSurface,
                modifier = Modifier.padding(start = 20.dp, top = 12.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.years, key = { it.year ?: 0 }) { y ->
                    ChoiceChip(y.year?.toString() ?: stringResource(R.string.stats_all_time), y == state.selected, onClick = { onSelect(y) })
                }
            }
        }

        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = top + HeaderHeight + 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapButton(Icons.Rounded.Add, R.string.map_zoom_in) { zoom(1.6) }
            MapButton(Icons.Rounded.Remove, R.string.map_zoom_out) { zoom(1 / 1.6) }
            MapButton(Icons.Rounded.CenterFocusStrong, R.string.map_recenter) { viewport = fit() }
            MapButton(
                if (land is MapLand.Dots) Icons.Rounded.Public else Icons.Rounded.BlurOn,
                if (land is MapLand.Dots) R.string.map_style_countries else R.string.map_style_dots,
                onToggleStyle,
            )
        }

        StatsSheet(
            state,
            expandedHeight = with(density) { (constraints.maxHeight * SheetExpandedFraction).toDp() }.coerceAtLeast(SheetPeek),
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
}

@Composable
private fun RouteCanvas(
    state: MapUiState,
    land: MapLand,
    projection: MercatorProjection,
    world: List<WorldPoint>,
    viewport: Viewport,
    area: Area,
    modifier: Modifier,
) {
    val c = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = c.onPrimaryContainer)
    val routePaths = remember(state.routes, projection) { state.routes.map { r -> r.path.map(projection::project) } }
    val shapes = (land as? MapLand.Countries)?.shapes
    val visitedCodes = remember(state.countries) { state.countries.map { it.countryCode }.toSet() }
    val countryPaths by produceState<CountryPaths?>(null, shapes, projection, visitedCodes) {
        value = shapes?.let { withContext(Dispatchers.Default) { countryPaths(it, projection, visitedCodes) } }
    }
    val landFill = c.surfaceContainerHighest.toArgb()
    val visitedFill = c.primaryContainer.toArgb()
    val border = c.outline.copy(alpha = 0.45f).toArgb()
    val paints = remember { CountryPaints() }
    Canvas(modifier) {
        val s = viewport.scale
        fun screen(w: WorldPoint) = Offset(((w.x - viewport.center.x) * s + area.cx).toFloat(), ((viewport.center.y - w.y) * s + area.cy).toFloat())

        // Filled countries, drawn in world coordinates through one matrix so panning doesn't rebuild paths.
        val cp = countryPaths
        if (land is MapLand.Countries && cp != null) drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            nc.save()
            // Only the map's own rectangle: the copies shifted by ±2π must not show past its edges.
            val tl = screen(WorldPoint(WorldBounds.minX, WorldBounds.maxY))
            val br = screen(WorldPoint(WorldBounds.maxX, WorldBounds.minY))
            nc.clipRect(tl.x, tl.y, br.x, br.y)
            nc.translate(area.cx, area.cy)
            nc.scale(s.toFloat(), -s.toFloat())
            nc.translate(-viewport.center.x.toFloat(), -viewport.center.y.toFloat())
            paints.fill.color = landFill
            paints.visited.color = visitedFill
            paints.border.color = border
            paints.border.strokeWidth = (0.8.dp.toPx() / s).toFloat()
            for (shift in floatArrayOf(-2 * PI.toFloat(), 0f, 2 * PI.toFloat())) {
                nc.save()
                nc.translate(shift, 0f)
                nc.drawPath(cp.land, paints.fill)
                nc.drawPath(cp.visited, paints.visited)
                nc.drawPath(cp.land, paints.border)
                nc.restore()
            }
            nc.restore()
        }

        // Dotted land on a grid anchored to the world, so dots travel with the map while panning.
        val mask = (land as? MapLand.Dots)?.mask
        if (mask != null) {
            val step = 7.dp.toPx()
            val ws = step / s
            val x0 = viewport.center.x - (area.cx) / s
            val x1 = viewport.center.x + (size.width - area.cx) / s
            // Only inside the map's bounds: past them the grid would invert to the poles and fill forever.
            val y0 = maxOf(viewport.center.y - (size.height - area.cy) / s, WorldBounds.minY)
            val y1 = minOf(viewport.center.y + area.cy / s, WorldBounds.maxY)
            val dots = ArrayList<Offset>(4096)
            var gy = floor(y0 / ws) * ws
            while (gy <= y1) {
                var gx = floor(x0 / ws) * ws
                while (gx <= x1) {
                    if (gx >= WorldBounds.minX && gx <= WorldBounds.maxX) {
                        val ll = projection.invert(WorldPoint(gx, gy))
                        if (mask.isLand(ll.lat, ll.lon)) dots += screen(WorldPoint(gx, gy))
                    }
                    gx += ws
                }
                gy += ws
            }
            drawPoints(dots, PointMode.Points, c.primary.copy(alpha = 0.28f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        }

        // Routes: thicker for routes flown more often.
        state.routes.forEachIndexed { i, route ->
            val pts = routePaths[i]
            val path = Path()
            var last: WorldPoint? = null
            pts.forEach { w ->
                val p = screen(w)
                if (last == null || abs(w.x - last!!.x) > PI) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                last = w
            }
            val width = (1.6f + 0.6f * min(route.flights, 5)).dp.toPx()
            drawPath(path, c.primary, style = Stroke(width, cap = StrokeCap.Round))
        }

        // Airports, then labels for the busiest dozen.
        state.airports.forEachIndexed { i, a ->
            val p = screen(world[i])
            val r = (3.5f + 1.2f * sqrt(min(a.visits, 16).toFloat())).dp.toPx()
            drawCircle(c.surface, r + 1.5.dp.toPx(), p)
            drawCircle(c.primary, r, p)
        }
        state.airports.take(12).forEachIndexed { i, a ->
            val p = screen(world[i])
            val text = measurer.measure(a.iata, labelStyle)
            val pad = 6.dp.toPx()
            val w = text.size.width + 2 * pad
            val h = text.size.height + 2.dp.toPx()
            // Right of the dot, or left of it when that would run off the screen.
            val right = p.x + 10.dp.toPx()
            val x = if (right + w > size.width - 4.dp.toPx()) p.x - 10.dp.toPx() - w else right
            val origin = Offset(x, p.y - h / 2)
            drawRoundRect(c.primaryContainer, origin, Size(w, h), CornerRadius(h / 2))
            drawText(text, topLeft = Offset(origin.x + pad, origin.y + 1.dp.toPx()))
        }
    }
}

private class CountryPaths(val land: android.graphics.Path, val visited: android.graphics.Path)

private class CountryPaints {
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL }
    val visited = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL }
    val border = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeJoin = android.graphics.Paint.Join.ROUND
    }
}

/** All countries as one world-plane path, plus the ones with a visited airport as another. */
private fun countryPaths(shapes: CountryShapes, projection: MercatorProjection, visited: Set<String>): CountryPaths {
    val land = android.graphics.Path()
    val hit = android.graphics.Path()
    for (country in shapes.countries) {
        val target = if (country.code in visited) hit else land
        for (ring in country.rings) {
            val pts = projection.unwrappedRing(ring)
            target.moveTo(pts[0], pts[1])
            var i = 2
            while (i < pts.size) { target.lineTo(pts[i], pts[i + 1]); i += 2 }
            target.close()
        }
    }
    // Borders are stroked from [land]; visited countries need theirs too.
    val all = android.graphics.Path(land).apply { addPath(hit) }
    return CountryPaths(all, hit)
}

@Composable
private fun MapButton(icon: ImageVector, label: Int, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) { Icon(icon, contentDescription = stringResource(label)) }
}

@Composable
private fun StatsSheet(state: MapUiState, expandedHeight: Dp, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // How far the sheet is pushed down from fully expanded: 0 = expanded, [collapsed] = peeking.
    val collapsed = with(density) { (expandedHeight - SheetPeek).toPx() }.coerceAtLeast(0f)
    val offset = remember { Animatable(Float.MAX_VALUE) }
    LaunchedEffect(collapsed) {
        offset.updateBounds(0f, collapsed)
        if (offset.value > collapsed) offset.snapTo(collapsed)
    }
    val settle: (Float) -> Unit = { velocity ->
        scope.launch {
            val target = sheetTarget(offset.value, velocity, collapsed, with(density) { 600.dp.toPx() })
            offset.animateTo(target, initialVelocity = velocity)
        }
    }
    // The list scrolls only once the sheet is fully up; dragging down at the top of the list pulls the sheet down.
    val nested = remember(collapsed) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0 || offset.value <= 0f) return Offset.Zero
                val used = (offset.value + available.y).coerceAtLeast(0f) - offset.value
                scope.launch { offset.snapTo(offset.value + used) }
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                val used = (offset.value + available.y).coerceAtMost(collapsed) - offset.value
                scope.launch { offset.snapTo(offset.value + used) }
                return Offset(0f, used)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offset.value <= 0f || offset.value >= collapsed) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .height(expandedHeight)
            .offset { IntOffset(0, offset.value.coerceIn(0f, collapsed).roundToInt()) }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(c.surfaceContainerLow)
            .nestedScroll(nested)
            .draggable(
                state = rememberDraggableState { delta -> scope.launch { offset.snapTo((offset.value + delta).coerceIn(0f, collapsed)) } },
                orientation = Orientation.Vertical,
                onDragStopped = { velocity -> settle(velocity) },
            )
            .padding(horizontal = 16.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.map_sheet_toggle)) {
                    scope.launch { offset.animateTo(if (offset.value > collapsed / 2) 0f else collapsed) }
                }
                .padding(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Box(Modifier.size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.outlineVariant))
        }
        if (!state.loading && state.airports.isEmpty()) {
            Text(
                stringResource(R.string.map_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp, start = 4.dp, end = 4.dp),
            )
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp, start = 4.dp, end = 4.dp)) {
            val compact = remember { CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT) }
            SheetStat(state.airports.size.toString(), stringResource(R.string.stats_airports), Modifier.weight(1f))
            SheetStat(state.countries.size.toString(), stringResource(R.string.stats_countries), Modifier.weight(1f))
            SheetStat(state.routes.size.toString(), stringResource(R.string.map_routes), Modifier.weight(1f))
            SheetStat(compact.format(LocalPrefs.current.distance.fromKm(state.km)), distanceUnitLabel(), Modifier.weight(1f))
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            state.countries.forEachIndexed { i, row -> CountryItem(row, Shapes.segmented(i, state.countries.size)) }
        }
    }
}

@Composable
private fun SheetStat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = FlyTheme.numeric.medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun CountryItem(row: CountryRow, shape: androidx.compose.ui.graphics.Shape) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(c.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(row.countryCode, style = MaterialTheme.typography.titleSmall, color = c.onPrimaryContainer) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                Locale("", row.countryCode).displayCountry.ifEmpty { row.countryCode },
                style = MaterialTheme.typography.titleMedium,
                color = c.onSurface,
            )
            Text(
                stringResource(
                    R.string.map_country_meta,
                    pluralStringResource(R.plurals.airport_count, row.airports, row.airports),
                    pluralStringResource(R.plurals.flight_count, row.flights, row.flights),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
        }
    }
}
