package app.tourdeck.os

import android.app.Activity
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class DriveTest {
    private var numbers = TripNumbers(1500f, 120_000, 45, 12_450_000.0)

    @Before fun host() {
        TourDeckOs.host = object : OsHost {
            override fun trip() = numbers
            override fun resetTrip() { numbers = TripNumbers(0f, 0, 0, 12_450_000.0) }
            override fun startDrive() = Unit
            override val selfAutoRunning = false
            override fun onDashboardCreated(activity: Activity) = Unit
            override fun onDashboardResumed() = Unit
            override fun onDashboardStopped() = Unit
            override fun open(activity: Activity, to: Destination) = true
        }
    }

    private fun fix(lat: Double, kmh: Float, error: Float = 5f) = Location("gps").apply {
        latitude = lat; longitude = 77.59; speed = kmh / 3.6f; accuracy = error
    }

    @Test fun showsSpeedAndTheAppsTrip() {
        TourDeckOs.onFix(fix(12.0, 60f))
        assertEquals(60, Drive.speedKmh)
        assertEquals(1500f, Drive.metres, 0f)
        assertEquals(45, Drive.averageKmh)
    }

    @Test fun ignoresWeakFixes() {
        TourDeckOs.onFix(fix(12.0, 40f))
        val before = Drive.location
        TourDeckOs.onFix(fix(13.0, 90f, error = 80f))
        assertSame(before, Drive.location)
    }

    @Test fun worksOutHeadingWithoutTouchingTheSharedFix() {
        TourDeckOs.onFix(fix(12.000, 60f))
        val north = fix(12.001, 60f)
        TourDeckOs.onFix(north)
        assertNotSame(north, Drive.location)
        assertEquals(false, north.hasBearing())
        assertEquals(0f, Drive.location!!.bearing, 1f)
    }

    @Test fun lostGpsIsNoticedByItself() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val places = app.getSystemService(LocationManager::class.java)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        Drive.check(app)
        TourDeckOs.onFix(fix(12.0, 60f))
        assertEquals(Drive.Gps.Live, Drive.gps)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        assertEquals(Drive.Gps.Lost, Drive.gps)
        TourDeckOs.onFix(fix(12.0, 60f))
        assertEquals(Drive.Gps.Live, Drive.gps)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        Drive.check(app)
        assertEquals(Drive.Gps.Off, Drive.gps)
        shadowOf(app).denyPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        Drive.check(app)
        assertEquals(Drive.Gps.NotAllowed, Drive.gps)
    }

    @Test fun aNewTripLeavesTheOdometer() {
        TourDeckOs.onFix(fix(12.0, 60f))
        TourDeckOs.host.resetTrip()
        Drive.refreshTrip()
        assertEquals("0.0 km", rideDistance(Drive.metres.toDouble()))
        assertEquals("12,450 km", rideDistance(Drive.totalMetres))
    }

    @Test fun oneWildFixDoesNotMoveTheRider() {
        repeat(2) { TourDeckOs.onFix(fix(12.0, 0f)) }
        TourDeckOs.onFix(fix(12.5, 0f))
        assertEquals(12.0, Drive.location!!.latitude, 0.0)
        TourDeckOs.onFix(fix(12.0001, 0f))
        assertEquals(12.0001, Drive.location!!.latitude, 0.0)
        TourDeckOs.onFix(fix(12.5, 0f))
        assertEquals("a second wild one, but not in a row", 12.0001, Drive.location!!.latitude, 0.0)
        TourDeckOs.onFix(fix(12.5, 0f))
        assertEquals("the rider is there after all", 12.5, Drive.location!!.latitude, 0.0)
        Drive.forget()
    }

    @Test fun aFixThatWasLongOnItsWayIsNotNow() {
        repeat(2) { TourDeckOs.onFix(fix(12.0, 0f)) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        TourDeckOs.onFix(fix(12.0002, 0f).apply { elapsedRealtimeNanos = 1 })
        assertEquals(12.0, Drive.location!!.latitude, 0.0)
        assertEquals("not where a trip starts", null, Drive.positionWithin(20_000))
        Drive.forget()
    }
}
