package app.tourdeck.os

import android.app.Activity
import android.location.Location
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class DriveTest {
    private var numbers = TripNumbers(1500f, 120_000, 45)

    @Before fun host() {
        TourDeckOs.host = object : OsHost {
            override fun trip() = numbers
            override fun resetTrip() { numbers = TripNumbers(0f, 0, 0) }
            override fun startDrive() = Unit
            override val selfAutoRunning = false
            override fun onDashboardCreated(activity: Activity) = Unit
            override fun onDashboardResumed() = Unit
            override fun openSelfAuto(activity: Activity) = Unit
            override fun openSettings(activity: Activity) = Unit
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
}
