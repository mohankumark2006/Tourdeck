package app.tourdeck.os

import android.location.LocationManager
import android.os.Looper
import app.tourdeck.os.FakeMaps.Companion.END
import app.tourdeck.os.FakeMaps.Companion.fix
import app.tourdeck.os.FakeMaps.Companion.line
import app.tourdeck.os.FakeMaps.Companion.routes
import app.tourdeck.os.FakeMaps.Companion.settle
import app.tourdeck.os.FakeMaps.Companion.standAt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The guidance from the choice of a place to the arrival, on a made-up road. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class NavTest {
    private val app = RuntimeEnvironment.getApplication()
    private val maps = FakeMaps()

    @Before fun start() {
        FakeMaps.host()
        Nav.stop()
        Drive.forget()
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        Drive.check(app)
        standAt(12.0, 77.0)
    }
    @After fun end() { Nav.stop(); Drive.forget(); maps.end(); DeckSettings.reset(app) }

    private fun preview(answer: String = routes()) { Nav.plan(END); settle(); maps.answer(answer) }
    private fun drive(answer: String = routes()) { preview(answer); Nav.start(app) }
    /** Fixes a second apart, slow enough to be no leap. */
    private fun ride(vararg to: Pair<Double, Double>) = to.forEach { (lat, lng) ->
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4)); TourDeckOs.onFix(fix(lat, lng))
    }
    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private fun card() = advice(Drive.gps)!!

    @Test fun thePreviewShowsOnlyWhatTheServiceSaid() {
        Nav.plan(END); settle()
        assertEquals(Nav.Phase.Loading, Nav.phase)
        assertEquals("Finding a route", card().big)
        maps.answer(routes())
        assertEquals(Nav.Phase.Preview, Nav.phase)
        val card = advice(Drive.gps) { "Arrive in $it" }!!
        assertEquals("2.0 km", card.big)
        assertEquals("2 min  •  Arrive in 120.0\nTest Palace", card.small)
    }

    @Test fun anotherRouteCanBeChosenBeforeTheStart() {
        preview(routes(line("A"), line("B", 90)))
        assertEquals(2, Nav.routes.size)
        Nav.choose(Nav.routes[1])
        assertEquals("B", Nav.route!!.via)
        Nav.start(app)
        assertEquals(180.0, Nav.secondsLeft, 1.0)
        assertEquals("the other one is gone", 1, Nav.routes.size)
    }

    @Test fun aFailureHasAReasonAndNoRoute() {
        Nav.plan(END); settle(); maps.fail()
        assertEquals("No connection", card().big)
        assertTrue(card().warning)
        assertNull(Nav.route)
        Nav.start(app)
        assertEquals("nothing to follow", Nav.Phase.Preview, Nav.phase)
        Nav.plan(END); settle(); maps.answer("""{"code":"NoRoute"}""", 400)
        assertEquals("No route", card().big)
        Nav.plan(END); settle(); maps.answer(routes())
        assertEquals("2.0 km", card().big)
    }

    @Test fun aLateRouteToTheOldPlaceIsIgnored() {
        Nav.plan(END); settle()
        Nav.plan(END.copy(name = "Second")); settle()
        maps.answer(routes(line("Second Road")), at = 1)
        maps.answer(routes(line("First Road")), at = 0)
        assertEquals("Second", Nav.place!!.name)
        assertEquals("Second Road", Nav.route!!.via)
    }

    @Test fun cancelledWhileLoadingStaysCancelled() {
        Nav.plan(END); settle()
        Nav.stop()
        maps.answer(routes())
        assertEquals(Nav.Phase.Idle, Nav.phase)
        assertNull(Nav.route)
    }

    @Test fun anOldPositionIsNoStart() {
        pass(150)
        Nav.plan(END); settle()
        assertEquals(0, maps.asked.size)
        assertEquals("Waiting for GPS", card().big)
        standAt(12.0, 77.0); settle()
        assertEquals(1, maps.asked.size)
        maps.answer(routes())
        assertEquals(Nav.Phase.Preview, Nav.phase)
    }

    @Test fun guidesFromTheStartToTheEnd() {
        drive()
        assertEquals("Turn right onto East Road", Nav.next!!.text)
        assertEquals(1002.0, Nav.toNext, 5.0)
        ride(12.004 to 77.0, 12.008 to 77.0)
        assertEquals(111.0, Nav.toNext, 5.0)
        assertEquals(1113.0, Nav.metresLeft, 10.0)
        assertEquals(67.0, Nav.secondsLeft, 2.0)
        ride(12.009 to 77.001, 12.009 to 77.005)
        assertTrue(Nav.next!!.arrive)
        ride(12.009 to 77.0075, 12.009 to 77.0091)
        assertEquals(Nav.Phase.Arrived, Nav.phase)
        assertEquals("You have arrived", card().big)
        assertEquals("one route was enough", 1, maps.asked.size)
    }

    /** A new screen reads the same guidance. Nothing about it belongs to a screen. */
    @Test fun screensComeAndGoWithoutANewRoute() {
        drive()
        ride(12.004 to 77.0)
        val route = Nav.route
        val left = Nav.metresLeft
        Nav.restore(app, Nav.save())
        SystemStatus.start(app); SystemStatus.stop(app)
        assertSame(route, Nav.route)
        assertEquals(left, Nav.metresLeft, 0.0)
        assertEquals(1, maps.asked.size)
    }

    @Test fun guidanceGoesOnAfterTheEndOfTheProcess() {
        drive()
        val saved = Nav.save()
        Nav.stop()
        Nav.restore(app, saved); settle()
        assertTrue("still driving when it is ended a second time", Nav.save()!!.getBoolean("driving"))
        maps.answer(routes())
        assertEquals(Nav.Phase.Driving, Nav.phase)
        assertEquals("Test Palace", Nav.place!!.name)
    }

    private fun note() = app.getSharedPreferences("route", android.content.Context.MODE_PRIVATE)
    /** The process is gone, and Android gives back nothing that a screen had saved. */
    private fun crash() { Nav.forget(); Nav.lookForCutOff(app) }

    @Test fun afterACrashTheRouteIsOfferedAndStartsOnlyWithAYes() {
        drive()
        val asked = maps.asked.size
        crash()
        assertEquals("Test Palace", Nav.cutOff!!.name)
        assertEquals(END.point, Nav.cutOff!!.point)
        ride(12.001 to 77.0, 12.002 to 77.0)
        assertEquals("nothing by itself", Nav.Phase.Idle, Nav.phase)
        assertEquals(asked, maps.asked.size)
        Nav.goOn(app, true); settle()
        assertNull(Nav.cutOff)
        maps.answer(routes())
        assertEquals(Nav.Phase.Driving, Nav.phase)
        crash()
        assertEquals("a second crash is no different", "Test Palace", Nav.cutOff!!.name)
    }

    @Test fun aNoIsNotAskedAgain() {
        drive(); crash()
        Nav.goOn(app, false)
        assertNull(Nav.cutOff)
        assertTrue(note().all.isEmpty())
        crash()
        assertNull(Nav.cutOff)
    }

    @Test fun onlyARouteThatRanIsOffered() {
        preview(); crash()
        assertNull("only looked at", Nav.cutOff)
        drive(); Nav.stop(); crash()
        assertNull("ended by the rider", Nav.cutOff)
        drive(); Nav.forget(); TourDeckOs.onAppSwipedAway(app); crash()
        assertNull("swiped away, seen by a new process", Nav.cutOff)
        drive(); ride(12.004 to 77.0, 12.008 to 77.0, 12.009 to 77.001, 12.009 to 77.005, 12.009 to 77.0075, 12.009 to 77.0091)
        assertEquals(Nav.Phase.Arrived, Nav.phase)
        crash()
        assertNull("arrived", Nav.cutOff)
    }

    @Test fun anotherPlaceOrWhatAndroidKeptNeedsNoQuestion() {
        drive()
        val saved = Nav.save()
        Nav.forget(); Nav.restore(app, saved); Nav.lookForCutOff(app)
        assertNull(Nav.cutOff)
        assertEquals("Test Palace", Nav.place!!.name)
        settle(); maps.answer(routes()); crash()
        Nav.plan(END.copy(name = "Elsewhere"))
        assertNull(Nav.cutOff)
    }

    @Test fun anOldOrDamagedNoteIsThrownAway() {
        val broken = listOf<(android.content.SharedPreferences.Editor) -> Unit>(
            { it.putLong("at", System.currentTimeMillis() - RouteNote.FRESH_MS - 1000) },
            { it.putLong("at", System.currentTimeMillis() + 3_600_000) },
            { it.putString("lat", "x") }, { it.putString("lng", "999") }, { it.putString("at", "x") }, { it.remove("lat") },
        )
        for (change in broken) {
            Nav.stop(); drive()
            note().edit().also(change).commit()
            crash()
            assertNull(Nav.cutOff)
            assertTrue(note().all.isEmpty())
        }
    }

    @Test fun theNumbersOfTheTripBeforeAreGone() {
        drive()
        ride(12.004 to 77.0, 12.008 to 77.0)
        Nav.stop()
        standAt(12.0, 76.998)
        drive()
        assertEquals("217 m beside the road", 2002.0, Nav.metresLeft, 10.0)
    }

    @Test fun aStartAwayFromTheRoadIsNotOffTheRoute() {
        standAt(12.0, 76.998)
        drive()
        repeat(8) { pass(4); standAt(12.0, 76.998); settle() }
        assertEquals("no new question while standing there", 1, maps.asked.size)
        assertEquals("220 m", card().big)
        assertEquals("To the start of the route", card().small)
        ride(12.0005 to 77.0)
        assertNull(Nav.toRoute)
        assertEquals("Turn right onto East Road", card().small)
    }

    @Test fun leavingTheRouteAsksForANewOneAndNotTooOften() {
        drive()
        ride(12.004 to 77.0, 12.004 to 77.002, 12.004 to 77.0022, 12.004 to 77.0024)
        settle()
        assertEquals(2, maps.asked.size)
        assertEquals("Off the route", card().big)
        maps.fail()
        assertEquals("No internet. Head back to the marked line.", card().small)
        // Four seconds apart: 80 seconds, but only a few questions.
        repeat(20) { ride(12.004 to 77.0024); settle(); if (maps.asked.size > 2) runCatching { maps.fail() } }
        assertTrue("${maps.asked.size} questions", maps.asked.size in 4..6)
        ride(12.005 to 77.0)
        assertEquals("back on the line", "Turn right onto East Road", card().small)
    }

    @Test fun backOnTheLineTheNewRouteIsNotNeeded() {
        drive()
        val first = Nav.route
        ride(12.004 to 77.0, 12.004 to 77.002, 12.004 to 77.0022, 12.004 to 77.0024)
        settle()
        ride(12.005 to 77.0)
        maps.answer(routes(line("Too late")))
        assertSame(first, Nav.route)
    }

    @Test fun withoutGpsTheCardStopsAdvising() {
        drive()
        ride(12.004 to 77.0)
        pass(6)
        assertEquals("No GPS signal", card().big)
        val left = Nav.metresLeft
        ride(12.005 to 77.0)
        assertEquals("Turn right onto East Road", card().small)
        assertTrue(Nav.metresLeft < left)
    }

    @Test fun theEndOfTheRoadIsNotCalledArrival() {
        Nav.plan(END.copy(point = Point(12.018, 77.0092))); settle()
        maps.answer(routes())
        assertTrue(card().small, card().small.endsWith("Test Palace, 1.0 km from the road"))
        Nav.start(app)
        ride(12.004 to 77.0, 12.008 to 77.0, 12.009 to 77.004, 12.009 to 77.007, 12.009 to 77.0091)
        assertEquals("End of the route", card().big)
    }

    @Test fun oneWrongFixIsNoReasonForANewRoute() {
        drive()
        ride(12.004 to 77.0, 12.0045 to 77.002, 12.005 to 77.0, 12.0055 to 77.0)
        settle()
        assertEquals(1, maps.asked.size)
        assertEquals("Turn right onto East Road", card().small)
    }

    /** At a fuel station 80 m beside the road, with a GPS that wanders by some metres. */
    @Test fun aStandingRiderGetsNoNewRoute() {
        drive()
        ride(12.004 to 77.0)
        repeat(30) { i -> pass(1); TourDeckOs.onFix(fix(12.004 + (i % 3) * 0.00003, 77.00075 + (i % 2) * 0.00004, 0f)) }
        settle()
        assertEquals(1, maps.asked.size)
    }

    @Test fun theNewRouteKeepsPlaceAndGuidance() {
        drive()
        ride(12.004 to 77.0, 12.004 to 77.002, 12.004 to 77.0022, 12.004 to 77.0024); settle()
        assertTrue("where the rider is moving to", "bearings=90,60;" in maps.asked[1])
        maps.answer(routes(line("New Road", 90)))
        assertEquals(Nav.Phase.Driving, Nav.phase)
        assertSame(END, Nav.place)
        assertEquals("New Road", Nav.route!!.via)
        assertEquals("the numbers of the new answer", 180.0, Nav.secondsLeft, 5.0)
        assertEquals("", Nav.message)
    }

    @Test fun ridingBackOnTheSameRoadAsksForANewRoute() {
        drive()
        ride(12.004 to 77.0, 12.006 to 77.0, 12.0055 to 77.0, 12.005 to 77.0)
        settle()
        assertEquals("not yet sure", 1, maps.asked.size)
        ride(12.0045 to 77.0, 12.004 to 77.0, 12.0035 to 77.0); settle()
        assertEquals(2, maps.asked.size)
        assertTrue(maps.asked[1], "bearings=180,60;" in maps.asked[1])
    }

    @Test fun withoutANetworkNothingIsAsked() {
        drive()
        val network = shadowOf(app.getSystemService(android.net.ConnectivityManager::class.java))
        val before = app.getSystemService(android.net.ConnectivityManager::class.java).activeNetworkInfo
        network.setDefaultNetworkActive(false); network.setActiveNetworkInfo(null)
        ride(12.004 to 77.0, 12.004 to 77.002, 12.004 to 77.0022, 12.004 to 77.0024)
        repeat(10) { ride(12.004 to 77.0024) }
        settle()
        assertEquals(1, maps.asked.size)
        assertEquals("No internet. Head back to the marked line.", card().small)
        network.setDefaultNetworkActive(true); network.setActiveNetworkInfo(before)
        ride(12.004 to 77.0024); settle()
        assertEquals("asks as soon as there is one", 2, maps.asked.size)
    }

    /** Every new route is wrong at once, as with a new road that is not on the map. */
    @Test fun aMapThatIsWrongHereDoesNotAskForEver() {
        drive()
        ride(12.004 to 77.0)
        var lng = 77.002
        repeat(60) {
            lng += 0.0003
            ride(12.004 to lng); settle()
            if (maps.asked.size > 1) runCatching { maps.answer(routes()) }
        }
        assertTrue("${maps.asked.size} questions in four minutes", maps.asked.size in 3..9)
    }

    @Test fun anotherPlaceOnTheWayEndsTheOldGuidance() {
        drive()
        ride(12.004 to 77.0)
        Nav.plan(END.copy(name = "Second")); settle()
        assertNull(Nav.route)
        maps.answer(routes(line("Second Road")))
        assertEquals("the rider starts it", Nav.Phase.Preview, Nav.phase)
        assertEquals("Second", Nav.place!!.name)
    }

    @Test fun cancelledWhileAskingForANewRouteStaysCancelled() {
        drive()
        ride(12.004 to 77.0, 12.004 to 77.002, 12.004 to 77.0022, 12.004 to 77.0024); settle()
        Nav.stop()
        maps.answer(routes())
        assertEquals(Nav.Phase.Idle, Nav.phase)
        assertNull(Nav.route)
    }

    @Test fun theVoiceSaysEachTurnOnceAndIsSilentWhenMuted() {
        val said = mutableListOf<String>()
        // What the speech service was given. It is no longer in the log: road names tell where somebody is.
        fun heard() = shadowOf(org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance()).spokenTextList
            .toList().also { said.clear(); said += it }
        org.robolectric.shadows.ShadowLog.clear()
        drive()
        org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { shadowOf(it).onInitListener.onInit(0) }
        ride(12.005 to 77.0, 12.0065 to 77.0, 12.0064 to 77.0, 12.0075 to 77.0, 12.0087 to 77.0, 12.0086 to 77.0, 12.0088 to 77.0)
        heard()
        assertEquals("$said", 2, said.size)
        assertTrue("$said", said[0].startsWith("In ") && said[0].endsWith(" metres, turn right onto East Road"))
        assertEquals("Turn right onto East Road", said[1])
        Nav.mute(app, true)
        ride(12.009 to 77.001, 12.009 to 77.005, 12.009 to 77.0075, 12.009 to 77.0091)
        assertEquals(Nav.Phase.Arrived, Nav.phase)
        assertEquals("muted", 2, heard().size)
        assertTrue(org.robolectric.shadows.ShadowLog.getLogs().none { "East Road" in it.msg })
        Nav.load(app)
        assertTrue("kept for the next start", Nav.muted)
        Nav.mute(app, false)
    }

    @Test fun newRoutesOnlyWhenTheRiderWantsThem() {
        DeckSettings.reroute.choose(app, false)
        drive()
        ride(12.001 to 77.0, 12.002 to 77.0, 12.003 to 77.0)
        val asked = maps.asked.size
        ride(12.004 to 77.002, 12.005 to 77.004, 12.006 to 77.006, 12.007 to 77.008, 12.008 to 77.010)
        pass(120)
        ride(12.009 to 77.012, 12.010 to 77.014)
        settle()
        assertEquals("nobody is asked", asked, maps.asked.size)
        assertEquals("Off the route", card().big)
        assertTrue(card().small, "off in Settings" in card().small)
        DeckSettings.reroute.choose(app, true)
        ride(12.011 to 77.016, 12.012 to 77.018)
        settle()
        assertEquals("and at once when it is wanted again", asked + 1, maps.asked.size)
    }

    @Test fun theVoiceKeepsItsVolumeAndItsWayWithTheMusic() {
        val audio = shadowOf(app.getSystemService(android.media.AudioManager::class.java))
        fun gain() = audio.lastAudioFocusRequest.audioFocusRequest.focusGain
        val phone = app.getSystemService(android.media.AudioManager::class.java).getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        DeckSettings.voiceVolume.choose(app, 40)
        drive()
        val speech = shadowOf(org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance())
        speech.onInitListener.onInit(0)
        ride(12.005 to 77.0, 12.0065 to 77.0)
        assertEquals("lowers", android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, gain())
        DeckSettings.voiceOverMusic.choose(app, VoiceOverMusic.Pause)
        ride(12.0075 to 77.0, 12.0087 to 77.0)
        assertEquals("pauses", android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, gain())
        assertEquals("the phone's volume is not ours", phone,
            app.getSystemService(android.media.AudioManager::class.java).getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
    }

    @Test fun carAndMotorcycleAreNeverMixedUp() {
        preview()
        assertTrue(card().note, card().note.endsWith("Car route. Some roads on it may be closed to motorcycles."))
        Nav.travelAs(app, TravelProfile.Motorcycle)
        assertEquals("nobody offers it", TravelProfile.Car, Nav.profile)
        // Chosen by hand: without a choice the first one offered counts, which a build with a server of its own changes.
        DeckSettings.profile.choose(app, TravelProfile.Car.name)
        Routing.providers = listOf(ValhallaRoutes("https://routes.test"), OsrmRoutes)
        Nav.travelAs(app, TravelProfile.Motorcycle); settle()
        assertTrue(maps.asked.last(), maps.asked.last().startsWith("https://routes.test/route?json="))
        maps.fail()
        assertEquals("No connection", card().big)
        assertEquals("no car route instead", 2, maps.asked.size)
        Nav.travelAs(app, TravelProfile.Car); settle(); maps.answer(routes())
        assertEquals(TravelProfile.Car, Nav.route!!.profile)
        assertTrue(maps.asked.last(), "project-osrm" in maps.asked.last())
    }
}
