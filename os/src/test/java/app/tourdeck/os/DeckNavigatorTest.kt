package app.tourdeck.os

import androidx.compose.runtime.saveable.SaverScope
import app.tourdeck.os.Destination.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckNavigatorTest {
    private var time = 10_000L
    private val opened = mutableListOf<Destination>()
    private var there = true
    private val nav = DeckNavigator(now = { time }) { there && opened.add(it) }

    private fun later() { time += 5_000 }

    @Test fun everyDestinationOpens() {
        Destination.entries.forEach {
            later()
            nav.onShown()
            assertTrue(it.name, nav.open(it))
            if (it.page) assertEquals(it, nav.current) else assertEquals(it, opened.last())
        }
        assertEquals(listOf(Settings, Trips, Fuel, About, SelfAuto), opened)
    }

    @Test fun backAlwaysEndsOnTheDashboard() {
        Destination.entries.filter { it.page }.forEach { start ->
            later()
            nav.open(start)
            var steps = 0
            while (nav.current != Home) {
                assertTrue(nav.back())
                assertTrue("$start goes round", ++steps <= 2)
            }
        }
    }

    @Test fun backFromPhoneGoesToApps() {
        nav.open(Apps)
        nav.open(Phone)
        assertEquals(Apps, nav.current.railItem)
        nav.back()
        assertEquals(Apps, nav.current)
        nav.back()
        assertEquals(Home, nav.current)
    }

    @Test fun backClosesTheSearchBeforeThePageUnderIt() {
        nav.open(Navigation)
        nav.search()
        assertTrue(nav.back())
        assertFalse(nav.searching)
        assertEquals(Navigation, nav.current)
    }

    @Test fun aQuickDoubleBackDoesNotLeaveTheApp() {
        nav.open(Music)
        later()
        assertTrue(nav.back())
        time += 200
        assertTrue("swallowed", nav.back())
        later()
        assertFalse("now it leaves", nav.back())
    }

    @Test fun aBackMeantForAClosingScreenDoesNotLeaveTheApp() {
        nav.open(Trips)
        later()
        nav.onShown()
        time += 100
        assertTrue(nav.back())
        later()
        assertFalse(nav.back())
    }

    @Test fun quickTapsOpenOneScreen() {
        assertTrue(nav.open(Trips))
        time += 50
        assertFalse(nav.open(Trips))
        assertFalse(nav.open(Fuel))
        assertFalse("nor change the page behind it", nav.open(Music))
        assertEquals(listOf(Trips), opened)
        assertEquals(Home, nav.current)
        nav.onShown()
        assertTrue(nav.open(Fuel))
    }

    /** Otherwise one screen that never came would lock the dashboard. */
    @Test fun aScreenThatNeverComesBlocksOnlyForAMoment() {
        nav.open(Trips)
        later()
        assertTrue(nav.open(Fuel))
    }

    @Test fun aScreenThatIsNotThereChangesNothing() {
        there = false
        assertFalse(nav.open(SelfAuto))
        assertEquals(Home, nav.current)
        assertTrue("and nothing waits for it", nav.open(Music))
    }

    @Test fun pickingAPageClosesTheSearch() {
        nav.search()
        nav.open(Music)
        assertFalse(nav.searching)
        nav.search()
        assertFalse("there is no map to search on", nav.searching)
    }

    private fun saved(from: DeckNavigator): Any =
        with(DeckNavigator.saver { true }) { SaverScope { true }.save(from)!! }

    @Test fun comesBackOnTheSamePage() {
        nav.open(Phone)
        assertEquals(Phone, DeckNavigator.saver { true }.restore(saved(nav))!!.current)
        nav.open(Navigation)
        nav.search()
        assertTrue(DeckNavigator.saver { true }.restore(saved(nav))!!.searching)
    }

    @Test fun aPageNobodyKnowsBecomesTheDashboard() {
        listOf(listOf("Radio", true), listOf("Trips", false), listOf(null, null)).forEach {
            assertEquals(Home, DeckNavigator.saver { true }.restore(it)!!.current)
        }
    }
}
