package app.tourdeck.os

import android.app.Activity
import android.Manifest
import android.location.Location
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.time.Duration

/** What has to hold when screens come and go around the shared parts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class LifecycleTest {
    private val app = RuntimeEnvironment.getApplication()
    private val first = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val second = Robolectric.buildActivity(Activity::class.java).setup().get()
    private var gpsAsked = 0

    @Before fun host() {
        TourDeckOs.host = object : OsHost {
            override fun trip() = TripNumbers(0f, 0, 0, 0.0)
            override fun resetTrip() = Unit
            override fun startDrive() { gpsAsked++ }
            override val selfAutoRunning = false
            override fun onDashboardCreated(activity: Activity) = Unit
            override fun onDashboardResumed() = Unit
            override fun onDashboardStopped() = Unit
            override fun open(activity: Activity, to: Destination) = true
        }
    }

    @After fun end() {
        Nav.stop()
        listOf(first, second).forEach { SystemStatus.stop(it); MediaHub.stop(it) }
        MediaHub.forget()
    }

    private fun receivers() = shadowOf(app).registeredReceivers.count { it.broadcastReceiver.javaClass.name.contains("SystemStatus") }

    @Test fun theHeaderListensOnceAndStopsWithItsScreen() {
        SystemStatus.start(first)
        SystemStatus.start(first)
        assertEquals(1, receivers())
        SystemStatus.stop(first)
        assertEquals(0, receivers())
        SystemStatus.stop(first)
    }

    @Test fun anOldScreenDoesNotSwitchOffTheNewOne() {
        SystemStatus.start(first)
        SystemStatus.start(second)
        SystemStatus.stop(first)
        assertEquals(1, receivers())
        SystemStatus.stop(second)
        assertEquals(0, receivers())
    }

    private fun player(): MediaController {
        val controller = MediaController(app, MediaSession(app, "test").sessionToken)
        shadowOf(controller).apply {
            setPackageName("music.app")
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Song").build())
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
        }
        shadowOf(app.getSystemService(MediaSessionManager::class.java)).addController(controller)
        return controller
    }

    @Test fun thePlayerIsFollowedOnceAndLetGo() {
        val player = player()
        MediaHub.start(first)
        MediaHub.start(first)
        assertEquals("Song", MediaHub.title)
        assertEquals(1, shadowOf(player).callbacks.size)
        MediaHub.start(second)
        MediaHub.stop(first)
        assertEquals("the new screen still follows it", 1, shadowOf(player).callbacks.size)
        MediaHub.stop(second)
        assertEquals(0, shadowOf(player).callbacks.size)
    }

    private fun fix() = Location("gps").apply { latitude = 12.0; longitude = 77.59; speed = 10f; accuracy = 5f }

    @Test fun lostGpsIsAskedForAgainOnceAndOnlyOnScreen() {
        TourDeckOs.onFix(fix())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        assertEquals("nobody is looking", 0, gpsAsked)
        SystemStatus.start(first)
        TourDeckOs.onFix(fix())
        TourDeckOs.onFix(fix())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        assertEquals(1, gpsAsked)
    }

    private fun route(driving: Boolean) = Bundle().apply {
        putString("name", "Mysore Palace"); putString("detail", "Mysuru")
        putDouble("lat", 12.3052); putDouble("lng", 76.6552); putBoolean("driving", driving)
    }

    @Test fun nothingIsSavedWithoutARoute() {
        assertNull(Nav.save())
        Nav.restore(app, null)
        assertEquals(Nav.Phase.Idle, Nav.phase)
    }

    /** GPS of this test may already know a place from another test; then the route is looked up at once. */
    @Test fun theDestinationSurvivesTheEndOfTheProcess() {
        Nav.restore(app, route(driving = true))
        assertEquals("Mysore Palace", Nav.place?.name)
        assertEquals(Nav.Phase.Loading, Nav.phase)
        val again = Nav.save()
        assertNotNull(again)
        assertEquals(12.3052, again!!.getDouble("lat"), 0.0)
    }

    @Test fun aRunningRouteIsNotReplacedAndACancelledOneStaysAway() {
        Nav.restore(app, route(driving = false))
        Nav.restore(app, route(driving = false).apply { putString("name", "Elsewhere") })
        assertEquals("Mysore Palace", Nav.place?.name)
        Nav.stop()
        assertNull(Nav.save())
        assertEquals(Nav.Phase.Idle, Nav.phase)
    }

    @Test fun anInterruptedQuestionIsNoAnswer() {
        val gps = Manifest.permission.ACCESS_FINE_LOCATION
        shadowOf(app).denyPermissions(gps)
        Access.onAnswer(first, emptyMap())
        assertFalse(Access.wasAnswered(first, gps))
        assertFalse(Access.onlyInSettings(first, gps))
        Access.onAnswer(first, mapOf(gps to false))
        assertTrue(Access.wasAnswered(first, gps))
        assertTrue("Android would show nothing", Access.onlyInSettings(first, gps))
        shadowOf(app).grantPermissions(gps)
        assertFalse(Access.onlyInSettings(first, gps))
    }

    @Test fun aPauseOfTheScreenKeepsThePlaceAndOnlyARouteNeedsGps() {
        assertFalse(TourDeckOs.guiding)
        val to = Place("Mall", "", Point(12.99, 77.60))
        Nav.restore(app, Bundle().apply {
            putString("name", to.name); putDouble("lat", to.point.lat); putDouble("lng", to.point.lng); putBoolean("driving", true)
        })
        assertTrue("guidance is on its way", TourDeckOs.guiding)
        // Home and back: the header, the music and the rest stop and start, the route does not notice.
        SystemStatus.start(first); SystemStatus.stop(first); SystemStatus.start(first)
        assertEquals("Mall", Nav.place?.name)
        assertTrue(Nav.save()!!.getBoolean("driving"))
        Nav.stop()
        assertFalse("nothing goes on after the end", TourDeckOs.guiding)
    }

    @Test fun aGapInTheTripIsToldInTheRideBar() {
        assertEquals("Trip\nhas a gap", tripLabel(TripState.Riding, Drive.Gps.Live, 600_000, gap = true))
        assertEquals("Trip\nno GPS", tripLabel(TripState.Riding, Drive.Gps.Lost, 600_000, gap = true))
        assertEquals("Trip\n10 min", tripLabel(TripState.Riding, Drive.Gps.Live, 600_000))
    }
}
