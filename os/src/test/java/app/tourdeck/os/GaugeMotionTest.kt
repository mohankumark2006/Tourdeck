package app.tourdeck.os

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.BroadcastFrameClock
import app.tourdeck.os.design.DeckMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the shown speed gets to the measured one, frame by frame. */
class GaugeMotionTest {
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock)
    private val shown = Animatable(0f)
    private var now = 0L
    private var job: Job? = null

    private fun go(to: Float) { job?.cancel(); job = scope.launch { shown.animateTo(to, DeckMotion.gauge()) } }
    private fun frames(ms: Int) = List(ms * 60 / 1000) { now += 16_666_667; clock.sendFrame(now); shown.value }

    @Test fun quickWithoutPassingItsGoal() {
        go(100f)
        val way = frames(1000)
        assertTrue("half way after ${way.indexOfFirst { it >= 50 } * 17} ms", way[12] > 50)
        assertTrue("nearly there after half a second: ${way[29]}", way[29] > 93)
        assertTrue(way.all { it <= 100f } && way.zipWithNext().all { (a, b) -> b >= a })
        assertEquals("ends on the measured speed", 100f, shown.value, 0f)
        assertFalse("and then rests", clock.hasAwaiters)
        scope.cancel()
    }

    /** A new speed every second, as GPS gives it: the hand always ends where the number is. */
    @Test fun aRideNeverDriftsApart() {
        listOf(12f, 34f, 57f, 78f, 95f, 95f, 95f, 60f, 20f, 0f).forEach {
            go(it)
            val way = frames(1000)
            assertEquals(it, way.last(), 0.5f)
            assertTrue("never below standing", way.min() > -0.5f)
        }
        scope.cancel()
    }
}
