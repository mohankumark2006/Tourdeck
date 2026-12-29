package app.tourdeck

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
}
