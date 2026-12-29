package app.tourdeck

import app.tourdeck.os.SpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SpeedAlertTest {
    @Before fun fresh() { SpeedAlert.shouldSound(0, 80, 0) }

    @Test fun offNeverSounds() = assertFalse(SpeedAlert.shouldSound(200, 0, 0))

    @Test fun soundsAboveTheLimitThenOnceAMinute() {
        assertFalse(SpeedAlert.shouldSound(80, 80, 0))
        assertTrue(SpeedAlert.shouldSound(81, 80, 1_000))
        assertFalse(SpeedAlert.shouldSound(95, 80, 60_000))
        assertTrue(SpeedAlert.shouldSound(95, 80, 61_000))
    }

    @Test fun hoveringStaysQuietButSlowingDownArmsItAgain() {
        assertTrue(SpeedAlert.shouldSound(82, 80, 0))
        assertFalse(SpeedAlert.shouldSound(79, 80, 1_000))
        assertFalse(SpeedAlert.shouldSound(82, 80, 2_000))
        assertFalse(SpeedAlert.shouldSound(77, 80, 3_000))
        assertTrue(SpeedAlert.shouldSound(82, 80, 4_000))
    }

    @Test fun limitsAreRoundInBothUnitsAndStayThemselves() {
        assertEquals(listOf(0, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120), SpeedAlert.limits(SpeedUnit.Kmh))
        assertEquals(listOf(0) + (20..75 step 5), SpeedAlert.limits(SpeedUnit.Mph).map { SpeedAlert.shown(it, SpeedUnit.Mph) })
        assertEquals("50 km/h read in miles", 31, SpeedAlert.shown(50, SpeedUnit.Mph))
    }

    /** 30 mph is 48.3 km/h, but kept as 48. */
    @Test fun noBeepWhileTheDialShowsJustTheLimit() {
        val limit = SpeedAlert.shown(SpeedUnit.Kmh.of(SpeedUnit.Mph.speed(30)), SpeedUnit.Mph)
        assertFalse(SpeedAlert.shouldSound(SpeedUnit.Mph.of(13.6f), limit, 0))
        assertTrue(SpeedAlert.shouldSound(SpeedUnit.Mph.of(13.7f), limit, 1_000))
    }
}
