package app.tourdeck.os

import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Where the weather gets its place from. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class NearbyTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(LocationManager::class.java)
    private val fine = Manifest.permission.ACCESS_FINE_LOCATION
    private val coarse = Manifest.permission.ACCESS_COARSE_LOCATION

    @Before fun start() {
        FakeMaps.host()
        Drive.forget()
        Nearby.forget()
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
    }

    private var found = 0
    private fun find() = Nearby.find(app) { found++ }

    private fun why() = (find() as Whereabouts.Unknown).problem
    private fun remember(from: String, lat: Double) = shadowOf(manager).setLastKnownLocation(from, Location(from).apply {
        latitude = lat; longitude = 77.5; accuracy = 900f; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    })

    @Test fun withoutPermissionThereIsNoPlace() {
        shadowOf(app).denyPermissions(fine, coarse)
        remember(LocationManager.NETWORK_PROVIDER, 12.0)
        assertEquals(WeatherProblem.NotAllowed, why())
    }

    @Test fun withLocationOffThereIsNoPlace() {
        shadowOf(app).grantPermissions(fine, coarse)
        shadowOf(manager).setLocationEnabled(false)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        assertEquals(WeatherProblem.LocationOff, why())
    }

    @Test fun anApproximatePlaceIsEnough() {
        shadowOf(app).denyPermissions(fine)
        shadowOf(app).grantPermissions(coarse)
        remember(LocationManager.NETWORK_PROVIDER, 12.0)
        assertEquals(12.0, (find() as Whereabouts.At).point.lat, 0.0)
    }

    @Test fun theDashboardsOwnGpsComesFirstAndNothingElseIsAsked() {
        shadowOf(app).grantPermissions(fine, coarse)
        remember(LocationManager.NETWORK_PROVIDER, 12.0)
        FakeMaps.standAt(13.0, 77.5)
        assertEquals(13.0, (find() as Whereabouts.At).point.lat, 0.0)
        assertTrue(shadowOf(manager).getRequestLocationUpdateListeners().isEmpty())
    }

    @Test fun withoutAnyPlaceItWaitsAndNeverTurnsOnGps() {
        shadowOf(app).grantPermissions(fine, coarse)
        assertEquals(WeatherProblem.NoPlace, why())
        assertTrue(shadowOf(manager).getLegacyLocationRequests(LocationManager.GPS_PROVIDER).isEmpty())
    }

    /** Before Android 11 there is no such question; there AndroidX listens for one answer. */
    @Test @Config(sdk = [28]) fun theNetworksAnswerComesLaterAndIsUsed() {
        shadowOf(app).denyPermissions(fine)
        shadowOf(app).grantPermissions(coarse)
        assertEquals("the screen does not wait", WeatherProblem.NoPlace, why())
        why()
        val asked = shadowOf(manager).getLegacyLocationRequests(LocationManager.NETWORK_PROVIDER)
        assertEquals("one question", 1, asked.size)
        shadowOf(manager).simulateLocation(Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 14.0; longitude = 77.5; accuracy = 900f; time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, found)
        assertEquals(14.0, (find() as Whereabouts.At).point.lat, 0.0)
        assertTrue("and it stopped listening", shadowOf(manager).getLegacyLocationRequests(LocationManager.NETWORK_PROVIDER).isEmpty())
    }
}
