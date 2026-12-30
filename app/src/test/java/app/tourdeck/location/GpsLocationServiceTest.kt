package app.tourdeck.location

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.location.LocationManager
import app.tourdeck.location.GpsLocationService.User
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

/** One GPS subscription, shared by the dashboard and Self Auto. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class GpsLocationServiceTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val gps = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val service = Robolectric.buildService(GpsLocationService::class.java)

    @Before fun allow() {
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    @After fun letGo() {
        User.values().forEach { GpsLocationService.release(context, it) }
    }

    /** Delivers the start the app just asked for. */
    private fun deliver(): GpsLocationService {
        val intent: Intent = shadowOf(context).nextStartedService!!
        service.get().onStartCommand(intent, 0, 1)
        return service.get()
    }

    private fun listeners() = shadowOf(gps).getLocationUpdateListeners(LocationManager.GPS_PROVIDER).size

    @Test fun bothUsersShareOneSubscription() {
        GpsLocationService.hold(context, User.DASHBOARD)
        deliver()
        GpsLocationService.hold(context, User.SELF_AUTO)
        deliver()
        assertEquals(1, listeners())
    }

    @Test fun selfAutoEndingKeepsTheDashboardRecording() {
        GpsLocationService.hold(context, User.DASHBOARD)
        deliver()
        GpsLocationService.hold(context, User.SELF_AUTO)
        deliver()
        GpsLocationService.release(context, User.SELF_AUTO)
        assertNull(shadowOf(context).nextStoppedService)
        assertFalse(shadowOf(service.get()).isForegroundStopped)
    }

    @Test fun swipingTheAppAwayStopsGpsUnlessSelfAutoStillNeedsIt() {
        GpsLocationService.hold(context, User.DASHBOARD)
        deliver()
        GpsLocationService.hold(context, User.SELF_AUTO)
        deliver()
        service.get().onTaskRemoved(null)
        assertNull(shadowOf(context).nextStoppedService)
        assertTrue(shadowOf(service.get()).isForegroundStopped)
        GpsLocationService.release(context, User.SELF_AUTO)
        assertNotNull(shadowOf(context).nextStoppedService)
    }

    @Test fun aStartNobodyWantsAnyMoreIsAnsweredAndEnds() {
        GpsLocationService.hold(context, User.DASHBOARD)
        GpsLocationService.release(context, User.DASHBOARD)
        deliver()
        assertNotNull(shadowOf(service.get()).lastForegroundNotification ?: shadowOf(service.get()).isForegroundStopped)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(0, listeners())
    }

    @Test fun noPermissionMeansNoService() {
        shadowOf(context).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        GpsLocationService.hold(context, User.DASHBOARD)
        assertNull(shadowOf(context).nextStartedService)
    }

    @Test fun aServiceThatAndroidEndedComesBackWithOneSubscription() {
        GpsLocationService.hold(context, User.DASHBOARD)
        deliver()
        service.get().onDestroy()
        assertEquals(0, listeners())
        GpsLocationService.hold(context, User.DASHBOARD)
        val again = Robolectric.buildService(GpsLocationService::class.java).get()
        again.onStartCommand(shadowOf(context).nextStartedService, 0, 1)
        assertEquals(1, listeners())
        again.onDestroy()
    }

    /** Android 8 throws this for a start from the background, Android 12 a kind of it. */
    private class Refusing(app: Context) : ContextWrapper(app) {
        override fun startService(service: Intent?): ComponentName = throw IllegalStateException("app is in background")
        override fun startForegroundService(service: Intent?): ComponentName = throw IllegalStateException("not allowed")
    }

    @Test fun aRefusedStartIsNoCrashAndTheNextOneWorks() {
        User.values().forEach { GpsLocationService.hold(Refusing(context), it) }
        assertNull(shadowOf(context).nextStartedService)
        GpsLocationService.hold(context, User.DASHBOARD)
        deliver()
        assertEquals(1, listeners())
        // Self Auto is not counted as a user it never became: GPS ends with the dashboard.
        GpsLocationService.release(context, User.DASHBOARD)
        assertNotNull(shadowOf(context).nextStoppedService)
    }

    @Test fun aRefusalWhileItRunsChangesNothing() {
        GpsLocationService.hold(context, User.DASHBOARD)
        deliver()
        GpsLocationService.hold(Refusing(context), User.DASHBOARD)
        assertEquals(1, listeners())
        GpsLocationService.release(context, User.DASHBOARD)
        assertNotNull(shadowOf(context).nextStoppedService)
    }

    @Test fun askingAgainAndAgainAddsNothing() {
        repeat(5) {
            GpsLocationService.hold(context, User.DASHBOARD)
            deliver()
        }
        assertEquals(1, listeners())
    }
}
