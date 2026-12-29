package app.tourdeck.os

import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** The speed from a GPS fix to the dial. Every fix here is made up; how good a real receiver is, only a ride tells. */
class SpeedTest : DrawTest() {
    private val app = RuntimeEnvironment.getApplication()
    private val places = app.getSystemService(LocationManager::class.java)
    private var lat = 12.0

    @Before fun start() {
        FakeMaps.host()
        Drive.forget()
        SpeedUnit.choose(app, SpeedUnit.Kmh)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        Drive.check(app)
        pass(1000)
    }

    @After fun end() { Drive.forget(); SpeedUnit.choose(app, SpeedUnit.Kmh) }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun fix(kmh: Float?, error: Float = 5f, speedError: Float? = null, ageMs: Long = 0) = Location("gps").apply {
        lat += (kmh ?: 0f) / 3.6 / 111_000
        latitude = lat; longitude = 77.59; accuracy = error
        kmh?.let { speed = it / 3.6f }
        speedError?.let { speedAccuracyMetersPerSecond = it }
        elapsedRealtimeNanos = (SystemClock.elapsedRealtime() - ageMs) * 1_000_000
    }

    private fun hear(kmh: Float?, error: Float = 5f, speedError: Float? = null) {
        pass(1000)
        TourDeckOs.onFix(fix(kmh, error, speedError))
    }

    private fun kmh() = TourDeckOs.speed?.let(SpeedUnit.Kmh::of)

    @Test fun fromTheFirstFixToTheSpeedNow() {
        assertNull(kmh())
        assertEquals(Drive.Gps.Searching, Drive.gps)
        hear(60f)
        assertEquals(60, kmh())
        assertEquals(Drive.Gps.Live, Drive.gps)
        hear(0f)
        hear(0f)
        assertEquals("standing is a speed", 0, kmh())
    }

    @Test fun oneMissingReportIsForgivenAnOldSpeedIsNot() {
        hear(80f)
        pass(2900)
        assertEquals("two reports late", 80, kmh())
        pass(700)
        assertNull("stale", kmh())
        assertEquals("the place still counts", Drive.Gps.Live, Drive.gps)
        assertEquals("Waiting for the speed", whyNoSpeed(Drive.gps))
        pass(1500)
        assertEquals(Drive.Gps.Lost, Drive.gps)
        hear(75f)
        assertEquals(75, kmh())
    }

    /** Before, such a receiver kept the last good speed on the dial for ever. */
    @Test fun brokenSpeedsDoNotKeepAnOldOneAlive() {
        hear(80f)
        repeat(3) { hear(-5f) }
        assertEquals(80, kmh())
        repeat(3) { hear(Float.NaN) }
        assertNull(kmh())
        assertEquals(Drive.Gps.Live, Drive.gps)
    }

    @Test fun aReportThatWasOnItsWayCountsFromWhenItWasMeasured() {
        pass(20_000)
        TourDeckOs.onFix(fix(50f, ageMs = 2000))
        assertEquals(50, kmh())
        pass(1600)
        assertNull(kmh())
        TourDeckOs.onFix(fix(90f, ageMs = 5000))
        assertNull("older than the last one", kmh())
    }

    @Test fun aRoughPlaceIsWeakNotLost() {
        hear(60f, error = 90f)
        assertEquals(Drive.Gps.Weak, Drive.gps)
        assertEquals("GPS signal is weak", whyNoSpeed(Drive.gps))
        assertNull("nobody vouches for this speed", kmh())
        assertNull(Drive.location)
        hear(61f, error = 90f, speedError = 0.6f)
        assertEquals("GPS vouches for this one", 61, kmh())
        assertNull("the place stays unknown", Drive.location)
        hear(62f)
        assertEquals(Drive.Gps.Live, Drive.gps)
        hear(62f, error = 90f)
        pass(5100)
        assertEquals(Drive.Gps.Lost, Drive.gps)
        assertNull(kmh())
    }

    @Test fun withoutPermissionOrLocationThereIsNoSpeed() {
        hear(60f)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        Drive.check(app)
        assertEquals(Drive.Gps.Off, Drive.gps)
        assertNull("at once, not when it is stale", kmh())
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        Drive.check(app)
        assertEquals("Location not allowed", whyNoSpeed(Drive.gps))
        assertNull(kmh())
    }

    @Test fun aJumpOfThePlaceBringsNoSpeed() {
        hear(40f)
        hear(40f)
        lat += 0.5
        hear(150f)
        assertEquals(40, kmh())
        lat -= 0.5
        hear(42f)
        assertEquals(42, kmh())
    }

    @Test fun bothUnitsAreRight() {
        val speeds = mapOf(0 to 0, 1 to 1, 48 to 30, 50 to 31, 80 to 50, 100 to 62, 160 to 99, 161 to 100, 245 to 152)
        speeds.forEach { (kmh, mph) -> assertEquals("$kmh km/h", mph, SpeedUnit.Mph.of(SpeedUnit.Kmh.speed(kmh))) }
        val back = mapOf(30 to 48, 55 to 89, 70 to 113, 100 to 161)
        back.forEach { (mph, kmh) -> assertEquals("$mph mph", kmh, SpeedUnit.Kmh.of(SpeedUnit.Mph.speed(mph))) }
        for (shown in 0..300) SpeedUnit.entries.forEach { assertEquals(shown, it.of(it.speed(shown))) }
    }

    @Test fun theUnitIsRememberedAndKilometresAreTheStart() {
        app.getSharedPreferences("tourdeck", 0).edit().clear().commit()
        SpeedUnit.load(app)
        assertEquals(SpeedUnit.Kmh, SpeedUnit.current)
        SpeedUnit.choose(app, SpeedUnit.Mph)
        SpeedUnit.load(app)
        assertEquals(SpeedUnit.Mph, SpeedUnit.current)
        app.getSharedPreferences("tourdeck", 0).edit().putString("speedUnit", "Knots").commit()
        SpeedUnit.load(app)
        assertEquals(SpeedUnit.Kmh, SpeedUnit.current)
    }

    private var speed by mutableStateOf<Int?>(50)
    private var unit by mutableStateOf(SpeedUnit.Kmh)
    private fun dial(name: String) = show(name, 520, 520) { Speedometer(speed, "Searching for GPS", Modifier.fillMaxSize(), unit) }
    private fun said(dial: Shown) = dial.nodes().firstNotNullOf { it.config.getOrNull(SemanticsProperties.ContentDescription) }.single()

    @Test fun theDialSaysWhatItShowsInBothUnits() {
        val dial = dial("dial-units")
        assertEquals("50 kilometres per hour", said(dial))
        unit = SpeedUnit.Mph; speed = 31; dial.settle()
        assertEquals("31 miles per hour", said(dial))
        speed = null; dial.settle()
        assertEquals("Speed unknown. Searching for GPS", said(dial))
    }

    @Test fun nearlyTheSameArcInBothUnitsAndAFullOnePastTheEnd() {
        fun arc(value: Int, of: SpeedUnit): Int {
            speed = value; unit = of
            return count(dial("dial-$value-$of").picture, cyan)
        }
        val slow = arc(80, SpeedUnit.Kmh)
        assertEquals(slow.toDouble(), arc(50, SpeedUnit.Mph).toDouble(), slow * 0.05)
        val full = arc(160, SpeedUnit.Kmh)
        assertTrue(full > slow * 1.5)
        assertEquals(full.toDouble(), arc(199, SpeedUnit.Kmh).toDouble(), full * 0.03)
    }
}
