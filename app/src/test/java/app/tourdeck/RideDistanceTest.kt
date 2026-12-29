package app.tourdeck

import android.location.Location
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Made-up routes with known lengths. They prove the rules, not how exact a real GPS is. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class RideDistanceTest {
    private val rule = RideDistance()
    private var now = 1_000_000L
    private var metres = 0.0
    private var ms = 0L

    private fun place(north: Double, east: Double, speed: Float?, accuracy: Float = 5f) = Location("gps").apply {
        latitude = 12.97 + north / 110_633.0
        longitude = 77.59 + east / 108_484.0
        this.accuracy = accuracy
        speed?.let { this.speed = it }
        elapsedRealtimeNanos = now * 1_000_000
    }

    private fun hear(fix: Location) = rule.next(fix, now).also {
        metres += it?.metres ?: 0f
        ms += it?.ms ?: 0
    }

    private fun go(north: Double, east: Double, speed: Float?, accuracy: Float = 5f, after: Long = 1_000): RideDistance.Step? {
        now += after
        return hear(place(north, east, speed, accuracy))
    }

    @Test fun oneMoveIsTheWayBetweenTwoPlaces() {
        go(0.0, 0.0, 20f)
        assertEquals(20f, go(20.0, 0.0, 20f)!!.metres, 0.1f)
        assertEquals("east as well as north", 20f, go(20.0, 20.0, 20f)!!.metres, 0.1f)
    }

    @Test fun aRoundOfTwoKilometresIsTwoKilometres() {
        // A circle of 2 km, 20 m a second.
        val radius = 2000 / (2 * Math.PI)
        for (i in 0..100) go(radius * sin(i * Math.PI / 50), radius * cos(i * Math.PI / 50), 20f)
        assertEquals(2000.0, metres, 5.0)
        assertEquals(100_000L, ms)
    }

    @Test fun theSpeedIsNotWhatIsCounted() {
        repeat(11) { go(it * 10.0, 0.0, 12f) }
        assertEquals("places say 100, speed times time says 120", 100.0, metres, 0.5)
    }

    @Test fun theSameFixCountsOnce() {
        go(0.0, 0.0, 20f)
        now += 1000
        val fix = place(20.0, 0.0, 20f)
        assertNotNull(hear(fix))
        assertNull("again", hear(fix))
        now += 200
        assertNull("again, later", hear(fix))
        assertEquals(20.0, metres, 0.1)
    }

    @Test fun aRepeatedPlaceIsCaughtUpNotDoubled() {
        go(0.0, 0.0, 20f)
        assertNull(go(0.0, 0.0, 20f))
        go(40.0, 0.0, 20f)
        assertEquals(40.0, metres, 0.2)
        assertEquals(2_000L, ms)
    }

    @Test fun placesThatCannotBeAreRefused() {
        go(0.0, 0.0, 20f)
        for ((lat, lon) in listOf(0.0 to 0.0, Double.NaN to 77.0, 12.0 to Double.POSITIVE_INFINITY, 91.0 to 77.0, 12.0 to 181.0)) {
            now += 100
            assertNull("$lat, $lon", hear(place(0.0, 0.0, 20f).apply { latitude = lat; longitude = lon }))
        }
        now += 100
        assertNull("no accuracy", hear(place(1.0, 0.0, 20f).apply { removeAccuracy() }))
        go(20.0, 0.0, 20f)
        assertEquals(20.0, metres, 0.1)
    }

    @Test fun roughPlacesAreRefusedUpToThirtyMetres() {
        go(0.0, 0.0, 20f)
        assertNull(go(50.0, 0.0, 20f, accuracy = 31f))
        assertNotNull(go(40.0, 0.0, 20f, accuracy = 30f))
        assertEquals(40.0, metres, 0.2)
    }

    @Test fun oldAndLatePlacesAreRefused() {
        val early = place(500.0, 0.0, 20f)
        now += 11_000
        assertNull("11 s on its way", hear(early))
        go(0.0, 0.0, 20f)
        val late = place(10.0, 0.0, 20f).apply { elapsedRealtimeNanos -= 500_000_000 }
        assertNull("overtaken by a newer one", hear(late))
    }

    @Test fun aNightOfDriftIsNothing() {
        go(0.0, 0.0, 0f)
        // An hour. The place wanders up to 25 m around, and the speed is not quite 0.
        for (i in 1..3600) go(25 * sin(i / 40.0), 25 * cos(i / 55.0) - 25, 0.4f, accuracy = 12f)
        assertEquals(0.0, metres, 0.0)
        assertEquals(0L, ms)
        go(25 * sin(90.0) + 10, 25 * cos(3600 / 55.0) - 25, 10f)
        assertEquals("setting off adds the first second, not the drift", 10.0, metres, 2.0)
    }

    @Test fun anUnsureSpeedOfAParkedBikeIsNoRide() {
        fun parked(speed: Float, unsure: Float) {
            now += 1000
            hear(place(now % 3 * 1.0, 0.0, speed).apply { speedAccuracyMetersPerSecond = unsure })
        }
        repeat(60) { parked(1.2f, 2f) }
        assertEquals(0.0, metres, 0.0)
    }

    @Test fun driftWithoutASpeedIsNothingEither() {
        for (i in 0..600) go(3 * sin(i / 3.0), 3 * cos(i / 4.0), null)
        assertEquals(0.0, metres, 0.0)
        assertEquals(0L, ms)
    }

    @Test fun aRideWithoutASpeedIsCounted() {
        for (i in 0..100) go(i * 8.0, 0.0, null)
        assertEquals(800.0, metres, 10.0)
        assertEquals(100_000.0, ms.toDouble(), 2_000.0)
    }

    @Test fun oneWildPlaceIsLeftOutAndTheWayStaysWhole() {
        go(0.0, 0.0, 20f)
        go(20.0, 0.0, 20f)
        assertNull(go(900.0, 400.0, 20f))
        go(60.0, 0.0, 20f)
        assertEquals(60.0, metres, 0.3)
    }

    @Test fun aLeapThatFitsNoSpeedIsWildToo() {
        go(0.0, 0.0, 10f)
        assertNull("90 m in a second at 36 km/h", go(90.0, 0.0, 10f))
        // Parked for ten minutes, one place 5 km away.
        repeat(600) { go(0.0, 0.0, 0f) }
        assertNull(go(5000.0, 0.0, 15f))
        go(0.0, 0.0, 0f)
        assertEquals(0.0, metres, 0.0)
    }

    /** Seen on the emulator after a restart of the phone. */
    @Test fun aLeapAfterAFewSilentSecondsIsWildToo() {
        go(0.0, 0.0, 20f)
        go(20.0, 0.0, 20f)
        assertNull("820 m in 8 s at 72 km/h", go(840.0, 0.0, 20f, after = 8_000))
        go(860.0, 0.0, 20f)
        assertEquals(40.0, metres, 0.3)
        go(860 + 230.0, 0.0, 20f, after = 8_000)
        assertEquals("but overtaking in between is possible", 270.0, metres, 0.5)
    }

    @Test fun whenGpsCorrectsItselfTheLeapIsNotAWay() {
        go(0.0, 0.0, 20f)
        assertNull(go(1000.0, 0.0, 20f))
        go(1020.0, 0.0, 20f)
        go(1040.0, 0.0, 20f)
        assertEquals("only what was ridden at the new place", 40.0, metres, 0.3)
    }

    @Test fun aLostSignalLeavesAHoleAndNoLeap() {
        repeat(6) { go(it * 20.0, 0.0, 20f) }
        go(100 + 200.0, 0.0, 20f, after = 10_000)
        assertEquals("ten seconds are bridged", 300.0, metres, 1.0)
        go(300 + 2400.0, 0.0, 20f, after = 120_000)
        assertEquals("two minutes are not", 300.0, metres, 1.0)
        go(2720.0, 0.0, 20f)
        assertEquals(320.0, metres, 1.0)
    }
}
