package app.tourdeck.location

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import app.tourdeck.PhoneLink
import app.tourdeck.SelfAuto
import app.tourdeck.TestClock
import app.tourdeck.TourHost
import app.tourdeck.Trip
import app.tourdeck.location.GpsLocationService.User
import app.tourdeck.os.TourDeckOs
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPausedSystemClock
import org.robolectric.shadows.ShadowSystemClock

/**
 * A ride that goes between the dashboard and Self Auto. The GPS service, the trip and the rules are the real ones; Android
 * Auto itself is not here, only what the app does when it comes and goes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 30, 31, 33, 34, 36])
class SwitchingTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val gps = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val service = Robolectric.buildService(GpsLocationService::class.java).get()
    private val host = TourHost(app)
    private val started = mutableListOf<Intent>()
    private var lat = 12.97
    /** The time of day when the phone was started. */
    private var wall = 1_800_000_000_000

    @Before fun fresh() {
        ShadowSystemClock.advanceBy(TestClock.later())
        TourDeckOs.host = host
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        app.getSharedPreferences("recording", Context.MODE_PRIVATE).edit().clear().commit()
        Trip.forget()
        Trip.load(app)
        Trip.discard(app)
        showDashboard()
    }

    @After fun letGo() {
        User.values().forEach { GpsLocationService.release(app, it) }
        PhoneLink.onStartedByUser()
        SelfAuto.onPicked()
        Trip.discard(app)
    }

    /** Gives the service every start that the app asked for, as Android does. */
    private fun deliver() {
        while (true) {
            val next = shadowOf(app).nextStartedService ?: return
            started += next
            if (next.component?.className == GpsLocationService::class.java.name) service.onStartCommand(next, 0, 1)
        }
    }

    private fun showDashboard() { host.startDrive(); host.onDashboardResumed(); deliver() }

    private fun enterSelfAuto() {
        host.onDashboardStopped()
        SelfAuto.onPicked()
        PhoneLink.onPicked()
        GpsLocationService.hold(app, User.SELF_AUTO)
        deliver()
        PhoneLink.onConnected()
    }

    private fun leaveSelfAuto() {
        GpsLocationService.release(app, User.SELF_AUTO)
        showDashboard()
    }

    private fun listeners() = shadowOf(gps).getLocationUpdateListeners(LocationManager.GPS_PROVIDER).size

    /** One place a second at 60 km/h. */
    private fun ride(seconds: Int) = repeat(seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        lat += 0.00015
        val fix = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = lat; longitude = 77.59; speed = 60 / 3.6f; accuracy = 5f
            time = wall + SystemClock.elapsedRealtime()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        // As often as there are subscriptions: a second one would count the way twice.
        repeat(listeners()) { GpsLocation.toTourDeck(app, fix); service.onPlace() }
    }

    @Test fun oneTripAndOneSubscriptionThroughManyVisits() {
        ride(10)
        val id = Trip.id
        val metres = Trip.metres
        val total = Trip.totalMetres
        repeat(12) {
            enterSelfAuto()
            assertEquals("in Self Auto", 1, listeners())
            ride(10)
            leaveSelfAuto()
            assertEquals("on the dashboard", 1, listeners())
            ride(10)
        }
        assertEquals("the same trip", id, Trip.id)
        assertEquals("nothing lost, nothing twice", 240 * 16.6, (Trip.metres - metres).toDouble(), 40.0)
        assertEquals("the odometer counts the same way", (Trip.metres - metres).toDouble(), Trip.totalMetres - total, 1.0)
        assertFalse(host.trip().gap)
    }

    @Test fun theDashboardNeverStartsSelfAuto() {
        repeat(12) {
            host.onDashboardStopped()
            showDashboard()
            ride(2)
        }
        assertTrue(started.isNotEmpty())
        assertEquals("only GPS", setOf(GpsLocationService::class.java.name), started.map { it.component?.className }.toSet())
        assertNull("no screen comes up", shadowOf(app).nextStartedActivity)
        assertTrue(SelfAuto.holdsScreenBack(loopback = true))
    }

    /** Android Auto crashes while the rider is back on the dashboard, again and again. */
    @Test fun aLostSessionLeavesTheRideAloneAndWaits() {
        ride(5)
        val id = Trip.id
        val metres = Trip.metres
        repeat(12) {
            enterSelfAuto()
            ride(5)
            host.onDashboardResumed()
            PhoneLink.onLostUnseen()
            leaveSelfAuto()
            assertTrue("nobody dials", SelfAuto.waitsForRider && !PhoneLink.isRetrying)
            assertEquals(PhoneLink.Problem.STOPPED, PhoneLink.problem.value)
            assertEquals(1, listeners())
            ride(5)
        }
        assertEquals(id, Trip.id)
        assertEquals(120 * 16.6, (Trip.metres - metres).toDouble(), 30.0)
        assertEquals("only GPS", setOf(GpsLocationService::class.java.name), started.map { it.component?.className }.toSet())
    }

    @Test fun whenBothAreGoneGpsRests() {
        enterSelfAuto()
        ride(3)
        GpsLocationService.release(app, User.SELF_AUTO)
        assertEquals("the dashboard still records", 1, listeners())
        GpsLocationService.release(app, User.DASHBOARD)
        service.onDestroy()
        assertEquals(0, listeners())
    }

    /** A phone that was switched off and on: its clock since the start begins at nothing again. */
    @Test fun afterARestartOfThePhoneTheSameTripGoesOn() {
        ride(30)
        Trip.save(app)
        val id = Trip.id
        val metres = Trip.metres
        val total = Trip.totalMetres
        // What memory held is gone, and the time of day goes on while the clock since the start begins again.
        val before = SystemClock.elapsedRealtime()
        Trip.forget()
        ShadowPausedSystemClock.reset()
        assertTrue("the clock went back", SystemClock.elapsedRealtime() < before)
        wall += before + 120_000
        Trip.load(app)
        assertEquals(id, Trip.id)
        assertEquals(metres, Trip.metres, 0.1f)
        assertEquals(total, Trip.totalMetres, 0.1)
        lat += 0.05
        ride(1)
        assertEquals("the way nobody saw is not made up", metres, Trip.metres, 0.1f)
        ride(10)
        assertEquals(metres + 166f, Trip.metres, 4f)
        assertEquals("the odometer never goes back", total + 166, Trip.totalMetres, 4.0)
    }
}
