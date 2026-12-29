package app.tourdeck.os

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardsTest : DrawTest() {
    @Test fun theGaugeFillsWithSpeedAndIsEmptyWithoutGps() {
        val fast = draw("speed-78", 520, 520) { Speedometer(78, "", Modifier.fillMaxSize()) }
        val slow = draw("speed-20", 520, 520) { Speedometer(20, "", Modifier.fillMaxSize()) }
        val none = draw("speed-none", 520, 520) { Speedometer(null, "GPS signal lost", Modifier.fillMaxSize()) }
        draw("speed-0", 520, 520) { Speedometer(0, "", Modifier.fillMaxSize()) }
        draw("speed-136", 520, 520) { Speedometer(136, "", Modifier.fillMaxSize()) }
        draw("speed-245", 520, 520) { Speedometer(245, "", Modifier.fillMaxSize()) }
        draw("speed-mph", 520, 520) { Speedometer(48, "", Modifier.fillMaxSize(), SpeedUnit.Mph) }
        assertTrue("number", count(fast, white) > 1500)
        assertTrue("arc grows", count(fast, cyan) > count(slow, cyan) * 1.5)
        assertTrue("no number", count(none, white) < count(fast, white) / 3)
        assertTrue("warning", count(none, yellow) > 50)
    }

    @Test fun weatherShowsOnlyWhatItKnows() {
        val loading = draw("weather-loading", 560, 180) { WeatherCard(Weather.Loading, Modifier.fillMaxSize()) }
        val off = draw("weather-unavailable", 560, 180) {
            WeatherCard(Weather.Unavailable("Weather unavailable"), Modifier.fillMaxSize())
        }
        val now = draw("weather-now", 560, 180) {
            WeatherCard(Weather.Now(28, Weather.Sky.PartlyCloudy, "Partly cloudy", "Bengaluru"), Modifier.fillMaxSize())
        }
        assertEquals("no sun while loading", 0, count(loading, yellow))
        assertEquals("no sun without weather", 0, count(off, yellow))
        assertTrue("sun", count(now, yellow) > 50)
        Weather.Sky.entries.forEach { sky ->
            draw("sky-$sky", 560, 180) { WeatherCard(Weather.Now(-3, sky, "$sky", "Leh"), Modifier.fillMaxSize()) }
        }
    }

    @Test fun musicWithoutAccessSaysSo() {
        assertEquals(false, MediaHub.hasAccess)
        draw("music-off", 540, 360) { MusicCard(Modifier.fillMaxSize()) }
        assertEquals("", MediaHub.title)
        assertEquals(false, MediaHub.playing)
        assertNull(MediaHub.liked)
        assertEquals(0L, MediaHub.positionMs())
    }

    @Test fun findsLikeButtonsOnly() {
        assertEquals(false, MediaHub.isLike("ADD_TO_COLLECTION Add to Liked Songs"))
        assertEquals(true, MediaHub.isLike("REMOVE_FROM_COLLECTION Remove from Liked Songs"))
        assertEquals(false, MediaHub.isLike("thumbs_up Like"))
        assertNull(MediaHub.isLike("thumbs_down Dislike"))
        assertNull(MediaHub.isLike("START_RADIO Start radio"))
        assertNull(MediaHub.isLike("TOGGLE_SHUFFLE Shuffle"))
    }

    @Test fun noRouteMeansNoAdvice() {
        Nav.stop()
        assertNull(advice(Drive.Gps.Live))
        // No position yet: the plan fails and says why, without a distance or a time.
        if (Drive.location == null) {
            Nav.plan(Place("Mysuru", "", Point(12.3, 76.6)))
            val said = advice(Drive.Gps.Searching)
            assertNotNull(said)
            assertTrue(said!!.warning)
            Nav.stop()
        }
    }

    @Test fun distancesRoundDown() {
        assertEquals("0.0 km", kilometres(99.0))
        assertEquals("126.4 km", kilometres(126_499.0))
        assertEquals("12,450 km", kilometres(12_450_900.0))
    }

    @Test fun theRideBarSaysWhatIsCounted() {
        assertEquals("Trip", tripLabel(TripState.Ready, Drive.Gps.Live, 0))
        assertEquals("Trip\n59 min", tripLabel(TripState.Riding, Drive.Gps.Live, 59 * 60_000L + 59_000))
        assertEquals("Trip\n1 h 07", tripLabel(TripState.Riding, Drive.Gps.Live, 67 * 60_000L))
        assertEquals("Trip\nno GPS", tripLabel(TripState.Riding, Drive.Gps.Lost, 67 * 60_000L))
        assertEquals("paused wins", "Trip\npaused", tripLabel(TripState.Paused, Drive.Gps.Lost, 0))
        assertEquals("Software\nOdometer", odometerLabel(OdometerState.Ok))
        OdometerState.entries.forEach { state -> assertTrue("$state", odometerLabel(state).contains("dometer")) }
    }

    @Test fun longDistancesFitTheRideBar() {
        fun bar(name: String, total: Double, trip: Float, odometer: OdometerState = OdometerState.Ok) {
            FakeMaps.host(TripNumbers(trip, 100 * 3_600_000L, 60, total, TripState.Riding, odometer))
            Drive.refreshTrip()
            draw(name, 1080, 110) { RideBar(Modifier.fillMaxSize()) {} }
        }
        bar("ride-new", 0.0, 0f)
        bar("ride-usual", 24_100.0, 18_600f)
        bar("ride-long", 999_999_000.0, 12_345_000f)
        bar("ride-unknown", 0.0, 900f, OdometerState.Unavailable)
        bar("ride-not-saved", 999_999_000.0, 999_900f, OdometerState.NotSaved)
    }
}
