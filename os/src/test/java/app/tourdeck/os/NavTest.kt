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
    @After fun end() { Nav.stop(); Drive.forget(); maps.end() }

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
}
