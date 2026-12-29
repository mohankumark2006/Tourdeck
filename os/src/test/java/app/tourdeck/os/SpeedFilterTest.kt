package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedFilterTest {
    private val filter = SpeedFilter()
    private var at = 1000L

    private fun next(kmh: Float?, moved: Float = 0f, error: Float = 10f, afterMs: Long = 1000): Int? {
        at += afterMs
        return filter.next(kmh?.div(3.6f), moved, error, at)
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
        assertEquals(0, next(null, moved = 3f).let { if (it == null) next(null, moved = 3f) else it })
    }

    @Test fun afterAGapTheNewSpeedCountsAtOnce() {
        next(120f)
        assertEquals(0, next(0f, afterMs = 60_000))
    }
}
