package app.flyrecorder.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapBoundsTest {
    private val w = 1000.0
    private val h = 600.0

    @Test fun cannotPanPastTheSouthernEdge() {
        val scale = 2000.0 // zoomed in: the map is much larger than the area
        val v = clampViewport(Viewport(WorldPoint(0.0, -50.0), scale), w, h)
        assertEquals(WorldBounds.minY + h / 2 / scale, v.center.y, 1e-9)
        val e = clampViewport(Viewport(WorldPoint(99.0, 0.0), scale), w, h)
        assertEquals(WorldBounds.maxX - w / 2 / scale, e.center.x, 1e-9)
    }

    @Test fun cannotZoomOutPastTheWholeMap() {
        val v = clampViewport(Viewport(WorldPoint(1.0, 1.0), 1.0), w, h)
        assertEquals(minScale(w, h), v.scale, 1e-9)
        // Whole map visible: centred on the axis where it's smaller than the area.
        assertTrue(v.center.x == 0.0 || v.center.y == (WorldBounds.minY + WorldBounds.maxY) / 2)
    }

    @Test fun viewInsideTheMapIsUntouched() {
        val v = Viewport(WorldPoint(2.0, -0.5), 3000.0)
        assertEquals(v, clampViewport(v, w, h))
    }

    @Test fun southernEdgeKeepsTasmaniaAndNewZealand() {
        val p = MercatorProjection(135.0)
        assertTrue(p.project(LatLon(-47.3, 167.5)).y > WorldBounds.minY) // Stewart Island
        assertTrue(p.invert(WorldPoint(0.0, WorldBounds.minY)).lat < -57.9)
    }

    @Test fun sheetSettlesByFlingThenByPosition() {
        assertEquals(500f, sheetTarget(100f, 2000f, 500f, 1000f), 0f)
        assertEquals(0f, sheetTarget(400f, -2000f, 500f, 1000f), 0f)
        assertEquals(0f, sheetTarget(200f, 10f, 500f, 1000f), 0f)
        assertEquals(500f, sheetTarget(300f, -10f, 500f, 1000f), 0f)
    }
}
