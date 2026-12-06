package app.flyrecorder.ui.map

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

data class LatLon(val lat: Double, val lon: Double)

/** World-plane point: Mercator radians, x east of the view's centre meridian, y north. */
data class WorldPoint(val x: Double, val y: Double)

private const val MAX_LAT = 82.0

/** Southern edge of the drawn map: south of this there's only Antarctica, stretched huge by Mercator. */
const val MAP_SOUTH_LAT = -58.0

private fun mercatorY(lat: Double): Double = ln(tan(PI / 4 + Math.toRadians(lat) / 2))

/** The finite world plane the map is drawn on: one turn of longitude, [MAP_SOUTH_LAT]..[MAX_LAT]. */
object WorldBounds {
    const val minX = -PI
    const val maxX = PI
    val minY = mercatorY(MAP_SOUTH_LAT)
    val maxY = mercatorY(MAX_LAT)
    val width get() = maxX - minX
    val height get() = maxY - minY
}

/** -180..180 */
fun wrapLon(lon: Double): Double = ((lon + 180) % 360 + 360) % 360 - 180

/**
 * The meridian to centre the map on: opposite the widest empty band of longitudes, so a set of
 * places spanning the Pacific (SYD, LAX, HND) is drawn in one piece instead of split at ±180°.
 */
fun centerLongitude(lons: List<Double>): Double {
    if (lons.isEmpty()) return 135.0
    val sorted = lons.map { (wrapLon(it) + 360) % 360 }.sorted()
    var bestGap = -1.0
    var gapStart = 0.0
    for (i in sorted.indices) {
        val a = sorted[i]
        val b = if (i + 1 < sorted.size) sorted[i + 1] else sorted[0] + 360
        if (b - a > bestGap) { bestGap = b - a; gapStart = a }
    }
    return wrapLon(gapStart + bestGap / 2 + 180)
}

/** Mercator with the given centre meridian. */
class MercatorProjection(val centerLon: Double) {
    fun project(p: LatLon): WorldPoint {
        val lat = Math.toRadians(p.lat.coerceIn(-MAX_LAT, MAX_LAT))
        return WorldPoint(Math.toRadians(wrapLon(p.lon - centerLon)), ln(tan(PI / 4 + lat / 2)))
    }

    fun invert(w: WorldPoint): LatLon =
        LatLon(Math.toDegrees(atan(sinh(w.y))), wrapLon(Math.toDegrees(w.x) + centerLon))
}

/**
 * A ring of interleaved lon, lat degrees as world-plane x, y. x is kept continuous along the ring
 * instead of wrapping at the view's seam, so a shape crossing it (Russia, Fiji) may run past ±π;
 * draw it again shifted by ±2π, clipped to [WorldBounds], to show the part on the other side.
 */
fun MercatorProjection.unwrappedRing(ring: FloatArray): FloatArray {
    val out = FloatArray(ring.size)
    var x = 0.0
    var prevLon = 0.0
    for (i in 0 until ring.size / 2) {
        val lon = ring[2 * i].toDouble()
        val lat = ring[2 * i + 1].toDouble()
        x = if (i == 0) project(LatLon(lat, lon)).x else x + Math.toRadians(wrapLon(lon - prevLon))
        prevLon = lon
        out[2 * i] = x.toFloat()
        out[2 * i + 1] = mercatorY(lat.coerceIn(-MAX_LAT, MAX_LAT)).toFloat()
    }
    return out
}

/** Points along the great circle from [a] to [b], both ends included. */
fun greatCircle(a: LatLon, b: LatLon, segments: Int = 48): List<LatLon> {
    fun vec(p: LatLon): DoubleArray {
        val la = Math.toRadians(p.lat); val lo = Math.toRadians(p.lon)
        return doubleArrayOf(cos(la) * cos(lo), cos(la) * sin(lo), sin(la))
    }
    val u = vec(a); val v = vec(b)
    val dot = (u[0] * v[0] + u[1] * v[1] + u[2] * v[2]).coerceIn(-1.0, 1.0)
    val omega = kotlin.math.acos(dot)
    if (omega < 1e-9) return listOf(a, b)
    return (0..segments).map { i ->
        val t = i.toDouble() / segments
        val s1 = sin((1 - t) * omega) / sin(omega)
        val s2 = sin(t * omega) / sin(omega)
        val x = s1 * u[0] + s2 * v[0]; val y = s1 * u[1] + s2 * v[1]; val z = s1 * u[2] + s2 * v[2]
        LatLon(Math.toDegrees(asin(z / sqrt(x * x + y * y + z * z))), Math.toDegrees(atan2(y, x)))
    }
}

/** What part of the world plane is on screen: [center] sits at the middle of the visible area. */
data class Viewport(val center: WorldPoint, val scale: Double)

/**
 * A viewport that shows all [points] inside a [width] × [height] area with [padding] on each side.
 * A tight cluster (one airport, or SYD–MEL) still shows at least [minSpan] radians of the world.
 */
fun fitViewport(points: List<WorldPoint>, width: Double, height: Double, padding: Double, minSpan: Double = 0.35): Viewport {
    if (points.isEmpty() || width <= 2 * padding || height <= 2 * padding) {
        return Viewport(WorldPoint(0.0, 0.0), max(width, 1.0) / (2 * PI))
    }
    val minX = points.minOf { it.x }; val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }; val maxY = points.maxOf { it.y }
    val spanX = max(maxX - minX, minSpan); val spanY = max(maxY - minY, minSpan)
    val scale = min((width - 2 * padding) / spanX, (height - 2 * padding) / spanY)
    return Viewport(WorldPoint((minX + maxX) / 2, (minY + maxY) / 2), scale)
}

/** Smallest scale allowed: the whole map fits in a [width] × [height] area. */
fun minScale(width: Double, height: Double): Double = min(width / WorldBounds.width, height / WorldBounds.height)

/**
 * Keeps the map edge from leaving the [width] × [height] area: when the map is larger than the area the
 * view can't pan past an edge, and along an axis where it's smaller it stays centred.
 */
fun clampViewport(v: Viewport, width: Double, height: Double): Viewport {
    val scale = max(v.scale, minScale(width, height))
    fun axis(c: Double, half: Double, lo: Double, hi: Double) =
        if (2 * half >= hi - lo) (lo + hi) / 2 else c.coerceIn(lo + half, hi - half)
    return Viewport(
        WorldPoint(
            axis(v.center.x, width / 2 / scale, WorldBounds.minX, WorldBounds.maxX),
            axis(v.center.y, height / 2 / scale, WorldBounds.minY, WorldBounds.maxY),
        ),
        scale,
    )
}

/**
 * Where a bottom sheet settles after a drag: offset 0 is expanded, [collapsed] is peeking. A fling
 * faster than [flingVelocity] (px/s, positive = down) goes its way; otherwise the nearer end wins.
 */
fun sheetTarget(offset: Float, velocity: Float, collapsed: Float, flingVelocity: Float): Float = when {
    velocity > flingVelocity -> collapsed
    velocity < -flingVelocity -> 0f
    else -> if (offset > collapsed / 2) collapsed else 0f
}
