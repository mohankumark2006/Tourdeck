package app.tourdeck.location

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import app.tourdeck.R
import app.tourdeck.Recording
import app.tourdeck.TestClock
import app.tourdeck.TourHost
import app.tourdeck.TourStore
import app.tourdeck.Trip
import app.tourdeck.location.GpsLocationService.User
import app.tourdeck.os.TourDeckOs
import java.time.Duration
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** What happens to a recording when screens go away, GPS goes away, or Android ends the process. Simulated, no real phone. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 30, 31, 33, 34, 36])
class RecordingRecoveryTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val gps = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val notices = app.getSystemService(NotificationManager::class.java)
    private var service = Robolectric.buildService(GpsLocationService::class.java).get()
    private var lat = 12.97

    @Before fun fresh() {
        ShadowSystemClock.advanceBy(TestClock.later())
        TourDeckOs.host = TourHost(app)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        app.getSharedPreferences("recording", Context.MODE_PRIVATE).edit().clear().commit()
        Trip.forget()
        Trip.load(app)
        Trip.discard(app)
    }

    @After fun letGo() = User.values().forEach { GpsLocationService.release(app, it) }

    private fun hold(user: User = User.DASHBOARD): Int {
        GpsLocationService.hold(app, user)
        return service.onStartCommand(shadowOf(app).nextStartedService, 0, 1)
    }

    private fun listeners() = shadowOf(gps).getLocationUpdateListeners(LocationManager.GPS_PROVIDER).size

    /** One fix a second at 60 km/h, through the one subscription. */
    private fun ride(seconds: Int, kmh: Float = 60f, move: Double = 0.00015) = repeat(seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        lat += move
        val fix = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = lat; longitude = 77.59; speed = kmh / 3.6f; accuracy = 5f
            time = 1_800_000_000_000 + SystemClock.elapsedRealtime()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        // What the subscription does with a fix, without the receiver's volume code, which needs the whole app.
        if (listeners() > 0) {
            GpsLocation.toTourDeck(app, fix)
            service.onPlace()
        }
    }

    private fun title(id: Int = 5) = shadowOf(notices).getNotification(id)?.let { shadowOf(it).contentTitle.toString() }
        ?: if (id == 5) shadowOf(service).lastForegroundNotification?.let { shadowOf(it).contentTitle.toString() } else null

    /** Everything in memory is gone, what is stored stays. Nobody says goodbye. */
    private fun endProcess() {
        val on = app.getSharedPreferences("recording", Context.MODE_PRIVATE).all.toMap()
        User.values().forEach { GpsLocationService.release(app, it) }
        service.onDestroy()
        app.getSharedPreferences("recording", Context.MODE_PRIVATE).edit().apply {
            on.forEach { (key, value) -> if (value is Boolean) putBoolean(key, value) }
        }.commit()
        Trip.forget()
        service = Robolectric.buildService(GpsLocationService::class.java).get()
        while (shadowOf(app).nextStartedService != null) Unit
        while (shadowOf(app).nextStoppedService != null) Unit
    }

    @Test fun aRecordingThatAndroidCutOffGoesOnWithTheSameTrip() {
        assertEquals("Android may start it again", Service.START_STICKY, hold())
        ride(31)
        Trip.save(app)
        val id = Trip.id
        val metres = Trip.metres
        val total = Trip.totalMetres
        endProcess()
        lat += 0.02
        assertEquals(Service.START_STICKY, service.onStartCommand(null, 0, 1))
        assertEquals(1, listeners())
        ride(1)
        assertEquals("no new trip", id, Trip.id)
        assertEquals("the way in between is not made up", metres, Trip.metres, 0.1f)
        assertEquals(total, Trip.totalMetres, 0.1)
        ride(10)
        assertEquals(metres + 166f, Trip.metres, 4f)
        val gap = Recording.gap(app)!!
        assertEquals(id, gap.trip)
        assertTrue(gap.to > gap.from)
        assertTrue(TourHost(app).trip().gap)
        Recording.onSeen(app)
        assertFalse("told once", TourHost(app).trip().gap)
        assertNotNull("still on the trips page", Recording.gap(app))
        Trip.discard(app)
        assertNull("the next trip has none", Recording.gap(app))
    }

    /** Android spaces the starts out by itself. However many there are: one trip, one subscription, and only what was measured. */
    @Test fun manyEndsInARowNeitherLoseNorInventAnything() {
        hold(); ride(31); Trip.save(app)
        val id = Trip.id
        val odometer = Trip.totalMetres - Trip.metres
        var counted = Trip.metres
        repeat(20) {
            endProcess()
            lat += 0.02
            service.onStartCommand(null, 0, 1)
            assertEquals(1, listeners())
            ride(1)
            assertEquals("end ${it + 1}: nothing made up", counted, Trip.metres, 0.1f)
            ride(10); Trip.save(app)
            counted = Trip.metres
        }
        assertEquals(id, Trip.id)
        assertEquals("30 s and 20 times 10 s at 60 km/h", (30 + 200) * 16.68f, Trip.metres, 60f)
        assertEquals("the odometer moved by the same", Trip.metres.toDouble(), Trip.totalMetres - odometer, 1.0)
        assertEquals(1, listeners())
    }

    @Test fun aPhoneThatLayStillMissedNothing() {
        hold(); ride(31); Trip.save(app)
        endProcess()
        hold(); ride(5, kmh = 0f, move = 0.0)
        assertNull(Recording.gap(app))
    }

    @Test fun whatTheRiderEndedDoesNotComeBack() {
        hold(); ride(31)
        service.onTaskRemoved(null)
        endProcess()
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertEquals(0, listeners())
        lat += 0.02
        hold(); ride(3)
        assertNull("the app was closed, so nobody expected a recording", Recording.gap(app))
    }

    @Test fun withoutThePermissionItSaysSoAndEnds() {
        hold(); ride(31); Trip.save(app)
        endProcess()
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
        assertEquals(0, listeners())
        assertEquals(app.getString(R.string.td_recording_stopped), title(6))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        hold()
        assertNull("the rider is back", shadowOf(notices).getNotification(6))
    }

    @Test fun aSelfAutoSessionIsNeverStartedAgain() {
        assertEquals(Service.START_NOT_STICKY, hold(User.SELF_AUTO))
        ride(31); Trip.save(app)
        endProcess()
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
        assertEquals(0, listeners())
    }

    @Test fun startedAgainWithoutPlacesTheRiderIsAsked() {
        hold(); ride(31); Trip.save(app)
        endProcess()
        service.onStartCommand(null, 0, 1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
        assertEquals(app.getString(R.string.td_recording_stopped), title())
        ride(1)
        assertEquals(app.getString(R.string.td_recording), title())
    }

    @Test fun theNoticeIsTrueWhenTheSignalGoesAndComes() {
        hold(); ride(5)
        assertEquals(app.getString(R.string.td_recording), title())
        val before = Trip.metres
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
        assertEquals(app.getString(R.string.td_recording_no_gps), title())
        ride(1)
        assertEquals(app.getString(R.string.td_recording), title())
        assertEquals("the tunnel is not counted", before, Trip.metres, 0.1f)
        assertEquals(1, listeners())
    }

    @Test fun theNoticeIsTrueWhenLocationIsSwitchedOff() {
        hold(); ride(3)
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowOf(gps).getLocationUpdateListeners(LocationManager.GPS_PROVIDER).forEach { it.onProviderDisabled(LocationManager.GPS_PROVIDER) }
        assertEquals(app.getString(R.string.td_recording_off), title())
        shadowOf(gps).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        ride(1)
        assertEquals(app.getString(R.string.td_recording), title())
    }

    @Test fun aHiddenRideGoesOnAndAPausedOneRests() {
        hold(); ride(5)
        GpsLocationService.onAppHidden(app)
        assertNull("riding", shadowOf(app).nextStoppedService)
        ride(5)
        assertEquals(149f, Trip.metres, 5f)
        GpsLocationService.onAppShown(app)
        assertNull("nothing is started twice", shadowOf(app).nextStartedService)
        Trip.pause(app)
        GpsLocationService.onTripChanged(app)
        assertEquals(app.getString(R.string.td_recording_paused), title())
        GpsLocationService.onAppHidden(app)
        assertNotNull("paused and hidden", shadowOf(app).nextStoppedService)
        service.onDestroy()
        assertEquals(0, listeners())
        GpsLocationService.onAppShown(app)
        service = Robolectric.buildService(GpsLocationService::class.java).get()
        service.onStartCommand(shadowOf(app).nextStartedService, 0, 1)
        assertEquals(1, listeners())
        val metres = Trip.metres
        Trip.resume(app)
        GpsLocationService.onTripChanged(app)
        ride(6)
        assertEquals("the same trip", metres + 83f, Trip.metres, 5f)
    }

    @Test fun aPausedTripKeepsGpsForSelfAuto() {
        hold(); hold(User.SELF_AUTO)
        Trip.start(app); Trip.pause(app)
        GpsLocationService.onAppHidden(app)
        assertNull(shadowOf(app).nextStoppedService)
        assertEquals(1, listeners())
    }

    @Test fun withoutARestartOfTheRecordingTheRiderIsTold() {
        hold(); ride(31); Trip.save(app)
        endProcess()
        GpsLocationService.onProcessStart(app)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(21))
        assertEquals(app.getString(R.string.td_recording_stopped), title(6))
        // Android was only late.
        service.onStartCommand(null, 0, 1)
        assertNull(shadowOf(notices).getNotification(6))
        assertEquals(1, listeners())
    }

    @Test fun nothingIsToldWhenTheRiderOpensTheAppOrNothingWasRecorded() {
        hold(); ride(31); Trip.save(app)
        endProcess()
        GpsLocationService.onProcessStart(app)
        hold()
        service.onTaskRemoved(null)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(21))
        assertNull(shadowOf(notices).getNotification(6))
        endProcess()
        GpsLocationService.onProcessStart(app)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(21))
        assertNull(shadowOf(notices).getNotification(6))
    }
}
