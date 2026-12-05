package app.flyrecorder.data

import app.flyrecorder.ui.theme.DarkMode
import app.flyrecorder.ui.theme.ThemeSeed
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    @Test fun convertsKilometresToMiles() {
        assertEquals(705L, DistanceUnit.Km.fromKm(705L))
        assertEquals(438L, DistanceUnit.Mi.fromKm(705L)) // SYD–MEL
        assertEquals(24_901.5, DistanceUnit.Mi.fromKm(40_075.0), 0.1) // the equator
        assertEquals(0L, DistanceUnit.Mi.fromKm(0L))
    }

    @Test fun timeSkeletons() {
        assertEquals("HHmm", ClockFormat.H24.timeSkeleton())
        assertEquals("hmma", ClockFormat.H12.timeSkeleton())
    }

    @Test fun storedNamesFallBackToDefaults() {
        assertEquals(ThemeSeed.Dusk, enumOr("Dusk", ThemeSeed.Sky))
        assertEquals(ThemeSeed.Sky, enumOr("Sunset", ThemeSeed.Sky)) // removed or renamed value
        assertEquals(DarkMode.System, enumOr<DarkMode>(null, DarkMode.System))
    }

    @Test fun defaultsSuitAnAustralianUser() {
        val d = UserPrefs()
        assertEquals(DistanceUnit.Km, d.distance)
        assertEquals(ClockFormat.H24, d.clock)
    }
}
