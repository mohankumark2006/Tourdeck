package app.tourdeck.os

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** How one page of the dashboard follows another, picture by picture. */
@RunWith(RobolectricTestRunner::class)
class PageTurnTest {
    private val app = RuntimeEnvironment.getApplication()
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock)
    private val turn = PageTurn(Destination.Home)
    private var now = 0L
    private var job: Job? = null

    @After fun end() { scope.cancel(); DeckSettings.reset(app) }

    /** As the dashboard does it: a new page takes the place of the one on its way. */
    private fun go(to: Destination) { job?.cancel(); job = scope.launch { turn.to(to) } }
    private fun frames(count: Int) = List(count) { now += 16_666_667; clock.sendFrame(now); turn.shown to turn.strength }

    @Test fun theOldPageGoesBeforeTheNewOneComes() {
        go(Destination.Music)
        assertTrue(turn.moving)
        val way = frames(30)
        val old = way.takeWhile { it.first == Destination.Home }.map { it.second }
        val new = way.drop(old.size).map { it.second }
        assertTrue("gone after ${old.size} pictures", old.size in 4..8)
        assertTrue("fades out: $old", old.zipWithNext().all { (a, b) -> b <= a })
        assertTrue("begins unseen: $new", new.first() < 0.05f)
        assertTrue("fades in without a step back: $new", new.zipWithNext().all { (a, b) -> b >= a } && new.all { it <= 1f })
        assertTrue("there within a third of a second", new.indexOf(1f) + old.size <= 22)
        assertFalse(turn.moving)
        assertFalse("and then rests", clock.hasAwaiters)
    }

    /** Seen on a film of the emulator: two pictures with a stretched arrow. */
    @Test fun theMapHasTimeToTakeItsNewSizeUnseen() {
        go(Destination.Navigation)
        val new = frames(30).dropWhile { it.first == Destination.Home }.map { it.second }
        assertTrue("$new", new.take(3).all { it == 0f })
        assertEquals(1f, new.last(), 0f)
    }

    @Test fun itComesFromTheSideItLiesOn() {
        fun side(to: Destination): Int { go(to); frames(30); assertEquals(to, turn.shown); return turn.side }
        assertEquals(1, side(Destination.Navigation))
        assertEquals(1, side(Destination.Music))
        assertEquals(1, side(Destination.Apps))
        assertEquals("a page of Apps", 1, side(Destination.Phone))
        assertEquals("and back", -1, side(Destination.Apps))
        assertEquals(-1, side(Destination.Home))
        assertEquals("a page of Home", 1, side(Destination.Weather))
        assertEquals(1, side(Destination.Navigation))
        assertEquals(-1, side(Destination.Home))
    }

    /** Five taps a tenth of a second or less apart: one movement, no page in between that nobody waits for. */
    @Test fun rapidTapsAreOneMovementToTheLastPage() {
        val seen = mutableListOf<Pair<Destination, Float>>()
        listOf(Destination.Navigation, Destination.Music, Destination.Apps, Destination.Navigation, Destination.Music).forEach {
            go(it)
            seen += frames(2)
        }
        assertTrue("never jumps back into view: $seen", seen.zipWithNext().all { (a, b) -> a.first != b.first || b.second <= a.second })
        seen += frames(30)
        assertEquals(listOf(Destination.Home, Destination.Music), seen.map { it.first }.distinct())
        assertEquals(1f, turn.strength, 0f)
        assertFalse(turn.moving)
        assertFalse(clock.hasAwaiters)
    }

    @Test fun backToTheSamePageOnTheWayOutJustShowsItAgain() {
        go(Destination.Music)
        frames(3)
        go(Destination.Home)
        val way = frames(30)
        assertTrue(way.all { it.first == Destination.Home })
        assertTrue(way.map { it.second }.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(1f, turn.strength, 0f)
        assertFalse(turn.moving)
    }

    @Test fun withReducedMotionItIsThereAtOnce() {
        DeckSettings.reduceMotion.choose(app, true)
        go(Destination.Apps)
        frames(3)
        assertEquals(Destination.Apps, turn.shown)
        assertEquals(1f, turn.strength, 0f)
        assertFalse(turn.moving)
    }
}
