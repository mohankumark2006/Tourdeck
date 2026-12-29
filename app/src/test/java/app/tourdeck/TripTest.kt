package app.tourdeck

import android.content.Context
import android.location.Location
import android.os.SystemClock
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class TripTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var lat = 12.97

    @Before fun fresh() {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(20))
        Trip.reset(context)
    }

    /** One fix a second. 0.00015 degrees of latitude is about 16.6 m, so 60 km/h. */
    private fun fix(kmh: Float = 60f, move: Double = 0.00015, accuracy: Float = 5f, afterMs: Long = 1_000) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(afterMs))
        lat += move
        Trip.onLocation(context, Location("gps").apply {
            latitude = lat; longitude = 77.59; speed = kmh / 3.6f; this.accuracy = accuracy
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
    }

    @Test fun countsDistanceTimeAndAverage() {
        repeat(61) { fix() }
        assertEquals(995f, Trip.metres, 10f)
        assertEquals(60_000L, Trip.movingMs)
        assertEquals(60.0, Trip.averageKmh.toDouble(), 1.0)
        assertEquals(60, Trip.speedKmh)
    }

    @Test fun parkedDriftAddsNothing() {
        fix(); repeat(30) { fix(kmh = 1f, move = 0.00002) }
        assertEquals(0f, Trip.metres, 0f)
        assertEquals(0L, Trip.movingMs)
    }

    @Test fun impossibleJumpIsNotDistance() {
        repeat(3) { fix() }
        val before = Trip.metres
        fix(move = 0.01)
        assertEquals(before, Trip.metres, 0f)
        fix()
        assertEquals(before + 16.6f, Trip.metres, 1f)
    }

    @Test fun tunnelStillCountsAsDistance() {
        repeat(2) { fix() }
        fix(move = 0.009, afterMs = 60_000)
        assertEquals(1012f, Trip.metres, 15f)
    }

    @Test fun poorFixIsIgnoredAndOldSpeedIsHidden() {
        fix(); fix(kmh = 90f, accuracy = 80f)
        assertEquals(60, Trip.speedKmh)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(6))
        assertNull(Trip.speedKmh)
    }

    @Test fun tenMinutesStoppedCountsAsABreak() {
        val full = Trip.untilBreakMs
        repeat(61) { fix() }
        assertEquals(full - 60_000L, Trip.untilBreakMs)
        repeat(300) { fix(kmh = 0f, move = 0.0) }
        assertEquals(full - 60_000L, Trip.untilBreakMs)
        repeat(301) { fix(kmh = 0f, move = 0.0) }
        assertEquals(full, Trip.untilBreakMs)
    }
}
