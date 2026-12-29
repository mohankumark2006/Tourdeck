package app.tourdeck.os

import app.tourdeck.os.FakeMaps.Companion.place
import app.tourdeck.os.FakeMaps.Companion.places
import app.tourdeck.os.FakeMaps.Companion.settle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class PlaceSearchTest {
    private val maps = FakeMaps()

    @Before fun fresh() = PlaceSearch.forget()
    @After fun end() { PlaceSearch.forget(); maps.end() }

    private fun names() = (PlaceSearch.found as PlaceSearch.Found.Places).list.map { it.name }
    private fun pause() = settle(PlaceSearch.PAUSE_MS + 50)

    @Test fun typingAsksOnceAfterAPause() {
        "mysore".indices.forEach { PlaceSearch.type("mysore".take(it + 1)); settle(100) }
        assertEquals(0, maps.asked.size)
        pause()
        assertEquals(1, maps.asked.size)
        assertTrue(PlaceSearch.searching)
        maps.answer(places(place("Palace", 77.1, 12.1)))
        assertEquals(listOf("Palace"), names())
        assertFalse(PlaceSearch.searching)
    }

    @Test fun twoLettersAreTooFewUnlessAskedFor() {
        PlaceSearch.type("ab")
        pause()
        assertEquals(0, maps.asked.size)
        PlaceSearch.search()
        settle()
        assertEquals(1, maps.asked.size)
    }

    @Test fun aLateOldAnswerDoesNotReplaceTheNewOne() {
        PlaceSearch.type("old place"); pause()
        PlaceSearch.type("new place"); pause()
        maps.answer(places(place("New", 77.1, 12.1)), at = 1)
        maps.answer(places(place("Old", 77.1, 12.1)), at = 0)
        assertEquals(listOf("New"), names())
        assertFalse(PlaceSearch.searching)
    }

    @Test fun emptyingTheFieldCancels() {
        PlaceSearch.type("palace"); pause()
        PlaceSearch.type("")
        maps.answer(places(place("Late", 77.1, 12.1)))
        assertEquals(PlaceSearch.Found.Nothing, PlaceSearch.found)
        assertFalse(PlaceSearch.searching)
    }

    @Test fun noInternetIsSaidAndCanBeRepeated() {
        PlaceSearch.type("palace"); pause()
        maps.fail()
        assertEquals(MapProblem.NoInternet, (PlaceSearch.found as PlaceSearch.Found.Problem).problem)
        PlaceSearch.search(); settle()
        maps.answer(places())
        assertTrue(names().isEmpty())
    }

    @Test fun theSameWordsAreNotAskedForTwice() {
        PlaceSearch.type("palace"); pause()
        maps.answer(places(place("Palace", 77.1, 12.1)))
        PlaceSearch.type("palaces"); pause()
        maps.answer(places())
        PlaceSearch.type("Palace ")
        assertEquals(listOf("Palace"), names())
        assertEquals(2, maps.asked.size)
    }

    @Test fun theListSaysHowFarAndWhat() {
        val pump = Place("Pump", "Main Road", Point(12.009, 77.0), "Fuel station")
        assertEquals("Fuel station  •  1.0 km direct  •  Main Road", placeDetail(pump, Point(12.0, 77.0)))
        assertEquals("nothing made up without GPS", "Fuel station  •  Main Road", placeDetail(pump, null))
    }
}
