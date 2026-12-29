package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedFilterTest {
    private val filter = SpeedFilter()
    private var at = 1000L

    private fun next(
        kmh: Float?, moved: Float = 0f, error: Float = 10f, afterMs: Long = 1000, speedError: Float? = null
    ): Int? {
        at += afterMs
        return filter.next(kmh?.div(3.6f), moved, error, at, speedError)?.let(SpeedUnit.Kmh::of)
    }

    @Test fun showsGpsSpeedAtOnce() {
        assertEquals(60, next(60f))
        assertEquals(72, next(72f))
        assertEquals(41, next(41f))
    }

    @Test fun parkedIsZero() {
        assertEquals(0, next(1.6f))
        assertEquals(4, next(4f))
    }

    @Test fun invalidSpeedsAreDropped() {
        next(50f)
        assertNull(next(-10f))
        assertNull(next(Float.NaN))
        assertNull(next(900f))
        assertEquals(51, next(51f))
    }

    @Test fun oneWildSpeedIsHeldBackButARealOneIsBelieved() {
        next(50f)
        assertNull(next(150f))
        assertEquals(51, next(51f))
        assertNull(next(150f))
        assertEquals(150, next(150f))
    }

    @Test fun withoutASpeedItUsesDistanceOverTime() {
        next(60f)
        assertEquals(60, next(null, moved = 16.7f))
        assertNull("a second says too little", next(null, moved = 3f))
        assertNull("nor do two: 18 km/h would hide in the error", next(null, moved = 3f))
        assertEquals("it stands", 0, next(null, moved = 3f).let { if (it == null) next(null, moved = 3f) else it })
    }

    /** Before, a ride at 29 km/h without a speed from GPS was shown as 0. */
    @Test fun aSlowRideWithoutASpeedIsNotStanding() {
        next(29f)
        assertNull(next(null, moved = 8f))
        assertEquals("the way counts from the last sure place", 29, next(null, moved = 16.1f))
    }

    @Test fun twoWildSpeedsAreBelievedOnlyIfTheyAgree() {
        next(50f)
        assertNull(next(150f))
        assertNull(next(320f))
        assertEquals(52, next(52f))
    }

    @Test fun hardBrakingAndAccelerationPassAtOnce() {
        listOf(0f, 38f, 71f, 98f, 120f, 86f, 50f, 15f, 0f).forEach { assertEquals(it.toInt(), next(it)) }
    }

    @Test fun nothingIsAveraged() {
        listOf(60f, 63f, 61f, 64f).forEach { assertEquals(it.toInt(), next(it)) }
        repeat(100) { assertEquals(87, next(87f)) }
    }

    @Test fun aSpeedGpsItselfDoubtsIsNotShown() {
        assertNull("also not as the first", next(70f, speedError = 6f))
        assertEquals(70, next(70f, speedError = 0.5f))
        assertNull(next(90f, speedError = 3.1f))
        assertEquals(74, next(74f, speedError = 2.9f))
    }

    @Test fun parkedStaysZeroWhileGpsIsUnsure() {
        assertEquals(0, next(4.5f, speedError = 1.4f))
        assertEquals(4, next(4f, speedError = 0.3f))
        assertEquals("once rolling, slow is still moving", 3, next(3f, speedError = 1.4f))
        assertEquals(0, next(2f, speedError = 0.3f))
        assertEquals("never held at 0 above 6 km/h", 6, next(6f, speedError = 2.9f))
    }

    @Test fun theFirstFixWithoutASpeedSaysNothing() = assertNull(next(null))

    @Test fun afterAGapTheNewSpeedCountsAtOnce() {
        next(120f)
        assertEquals(0, next(0f, afterMs = 60_000))
    }
}
