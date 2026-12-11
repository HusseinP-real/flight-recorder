package app.flyrecorder.ui.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flyrecorder.data.Airports
import app.flyrecorder.data.CountryShapes
import app.flyrecorder.ui.map.CountryDetailTolerances
import app.flyrecorder.ui.map.LatLon
import app.flyrecorder.ui.map.MercatorProjection
import app.flyrecorder.ui.map.WorldPoint
import app.flyrecorder.ui.map.centerLongitude
import app.flyrecorder.ui.map.countryDetailLevel
import app.flyrecorder.ui.map.fitViewport
import app.flyrecorder.ui.map.greatCircle
import app.flyrecorder.ui.map.simplifyLine
import app.flyrecorder.ui.map.unwrappedRing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.min

@Immutable
data class RouteMapColors(
    val land: Color,
    val visited: Color,
    val route: Color,
    val dot: Color,
    val dotRing: Color,
)

private class RouteGeometry(
    val projection: MercatorProjection,
    /** Great-circle arcs in world coordinates, x kept continuous, with how many times each was flown. */
    val arcs: List<Pair<List<WorldPoint>, Int>>,
    val airports: List<WorldPoint>,
)

private class LandPaths(val land: android.graphics.Path, val visited: android.graphics.Path)

private fun routeGeometry(routes: List<ReviewRoute>): RouteGeometry? {
    val codes = routes.flatMap { listOf(it.a, it.b) }.distinct()
    val places = codes.mapNotNull { Airports[it] }
    if (places.isEmpty()) return null
    val projection = MercatorProjection(centerLongitude(places.map { it.lon }))
    val arcs = routes.mapNotNull { r ->
        val a = Airports[r.a] ?: return@mapNotNull null
        val b = Airports[r.b] ?: return@mapNotNull null
        var prev: Double? = null
        val pts = greatCircle(LatLon(a.lat, a.lon), LatLon(b.lat, b.lon)).map { ll ->
            val w = projection.project(ll)
            var x = w.x
            prev?.let { p -> while (x - p > PI) x -= 2 * PI; while (p - x > PI) x += 2 * PI }
            prev = x
            WorldPoint(x, w.y)
        }
        pts to r.flights
    }
    return RouteGeometry(projection, arcs, places.map { projection.project(LatLon(it.lat, it.lon)) })
}

private fun landPaths(shapes: CountryShapes, projection: MercatorProjection, visited: Set<String>, level: Int): LandPaths {
    val land = android.graphics.Path()
    val lit = android.graphics.Path()
    val tol = CountryDetailTolerances[level]
    for (country in shapes.countries) {
        val target = if (country.code in visited) lit else land
        for (ring in country.rings) {
            val pts = simplifyLine(projection.unwrappedRing(ring), tol)
            if (pts.size < 6) continue
            target.moveTo(pts[0], pts[1])
            var i = 2
            while (i < pts.size) { target.lineTo(pts[i], pts[i + 1]); i += 2 }
            target.close()
        }
    }
    return LandPaths(land, lit)
}

/**
 * A still map of [routes]: countries (the [visitedCountries] lit up), the routes as great-circle arcs
 * (thicker the more often flown) and the airports as dots, fitted to the space with [padding].
 */
@Composable
fun RouteMap(
    shapes: CountryShapes?,
    routes: List<ReviewRoute>,
    visitedCountries: Set<String>,
    colors: RouteMapColors,
    modifier: Modifier = Modifier,
    padding: Dp = 28.dp,
    routeWidth: Dp = 2.5.dp,
) {
    val geometry = remember(routes) { routeGeometry(routes) } ?: return
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toDouble()
        val h = constraints.maxHeight.toDouble()
        val pad = with(density) { padding.toPx() }.toDouble()
        val viewport = remember(geometry, w, h, pad) {
            fitViewport(geometry.arcs.flatMap { it.first } + geometry.airports, w, h, pad, minSpan = 0.3)
        }
        val level = countryDetailLevel(viewport.scale)
        val paths by produceState<LandPaths?>(null, shapes, geometry, visitedCountries, level) {
            value = shapes?.let { withContext(Dispatchers.Default) { landPaths(it, geometry.projection, visitedCountries, level) } }
        }
        val landPaint = remember(colors) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colors.land.toArgb() } }
        val visitedPaint = remember(colors) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colors.visited.toArgb() } }
        val baseWidth = with(density) { routeWidth.toPx() }
        val dotRadius = with(density) { 4.dp.toPx() }
        val ringWidth = with(density) { 2.dp.toPx() }

        Canvas(Modifier.matchParentSize()) {
            val s = viewport.scale.toFloat()
            val cx = viewport.center.x.toFloat()
            val cy = viewport.center.y.toFloat()
            fun screen(p: WorldPoint) = Offset(size.width / 2 + (p.x.toFloat() - cx) * s, size.height / 2 - (p.y.toFloat() - cy) * s)

            paths?.let { p ->
                drawIntoCanvas { canvas ->
                    val nc = canvas.nativeCanvas
                    // A shape near the view's seam may sit a full turn away: draw the neighbours too.
                    for (shift in floatArrayOf(-2 * PI.toFloat(), 0f, 2 * PI.toFloat())) {
                        nc.save()
                        nc.translate(size.width / 2, size.height / 2)
                        nc.scale(s, -s)
                        nc.translate(-cx + shift, -cy)
                        nc.drawPath(p.land, landPaint)
                        nc.drawPath(p.visited, visitedPaint)
                        nc.restore()
                    }
                }
            }
            for ((pts, flights) in geometry.arcs) {
                val path = Path()
                pts.forEachIndexed { i, pt -> screen(pt).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                val width = baseWidth * min(1f + 0.35f * (flights - 1), 2.4f)
                drawPath(path, colors.route, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            for (pt in geometry.airports) {
                val o = screen(pt)
                drawCircle(colors.dotRing, dotRadius + ringWidth, o)
                drawCircle(colors.dot, dotRadius, o)
            }
        }
    }
}
