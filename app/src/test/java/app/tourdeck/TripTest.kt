package app.tourdeck

import android.content.Context
import android.location.Location
import android.os.SystemClock
import app.tourdeck.location.GpsLocation
import app.tourdeck.os.TourDeckOs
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
@Config(application = android.app.Application::class, sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class TripTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var lat = 12.97

    @Before fun fresh() {
        ShadowSystemClock.advanceBy(TestClock.later())
        Trip.reset(context)
        kotlinx.coroutines.runBlocking { TourStore.get(context).run { trips().forEach { deleteTrip(it.id) } } }
    }

    /** One fix a second. 0.00015 degrees of latitude is about 16.6 m, so 60 km/h. */
    private fun fix(kmh: Float = 60f, move: Double = 0.00015, accuracy: Float = 5f, afterMs: Long = 1_000) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(afterMs))
        lat += move
        Trip.onLocation(context, Location("gps").apply {
            latitude = lat; longitude = 77.59; speed = kmh / 3.6f; this.accuracy = accuracy
            time = 1_800_000_000_000 + SystemClock.elapsedRealtime()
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

    @Test fun theOdometerCountsOnAndOutlivesTripsAndTheApp() {
        val start = Trip.totalMetres
        repeat(61) { fix() }
        val ridden = Trip.metres.toDouble()
        assertEquals(995.0, ridden, 10.0)
        assertEquals(ridden, Trip.totalMetres - start, 0.5)
        Trip.reset(context)
        assertEquals(0f, Trip.metres, 0f)
        assertEquals(ridden, Trip.totalMetres - start, 0.5)
        // A jump, a weak fix and standing still add nothing.
        fix(); fix(move = 0.01); fix(accuracy = 80f); fix(kmh = 0f)
        assertEquals(ridden, Trip.totalMetres - start, 0.5)
        Trip.save(context)
        val saved = context.getSharedPreferences("trip", Context.MODE_PRIVATE).getLong("total", 0L)
        assertEquals(Trip.totalMetres, Double.fromBits(saved), 0.0)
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

    /** Batch 10: what GPS did not see is not made up. Until then a tunnel counted as a straight line. */
    @Test fun onlyAShortGapCounts() {
        repeat(2) { fix() }
        fix(move = 0.00075, afterMs = 5_000)
        assertEquals("five seconds late", 99.5f, Trip.metres, 2f)
        fix(move = 0.009, afterMs = 60_000)
        assertEquals("a minute in a tunnel", 99.5f, Trip.metres, 2f)
        fix()
        assertEquals("and on", 116f, Trip.metres, 2f)
        assertEquals("the lost minute is no moving time", 7_000L, Trip.movingMs)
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

    @Test fun finishedTripKeepsItsRouteAndStops() = kotlinx.coroutines.runBlocking {
        val store = TourStore.get(context)
        repeat(41) { fix() }
        repeat(6 * 60) { fix(kmh = 0f, move = 0.0) }
        repeat(40) { fix() }
        val trip = Trip.current()!!
        Trip.reset(context)
        assertNull(Trip.current())
        assertEquals(listOf(trip), store.trips())
        val route = store.route(trip.id)
        assertEquals(trip.metres / 66.4f, route.points.size.toFloat(), 2f)
        assertEquals(1, route.stops.size)
        assertEquals(360_000f, route.stops[0].ms.toFloat(), 10_000f)
        assertEquals(664f, route.stops[0].metres, 70f)
        store.deleteTrip(trip.id)
        assertEquals(emptyList<TripRecord>(), store.trips())
        assertEquals(0, store.route(trip.id).points.size)
    }

    @Test fun aTripThatWentNowhereIsNotKept() = kotlinx.coroutines.runBlocking {
        repeat(10) { fix() }
        Trip.reset(context)
        assertEquals(emptyList<TripRecord>(), TourStore.get(context).trips())
    }

    /** The dial, the panel beside Android Auto and the alert get the checked speed, from the same fix as the trip. */
    @Test fun oneFixReachesTheTripAndTheOneSpeed() {
        TourDeckOs.host = TourHost(context)
        fun hear(speed: Float) {
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            GpsLocation.toTourDeck(context, Location("gps").apply {
                latitude = lat; longitude = 77.59; accuracy = 4f; time = 1_800_000_000_000; this.speed = speed
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
        }
        hear(20f)
        assertEquals(20f, TourDeckOs.speed!!, 0f)
        assertEquals(72, Trip.speedKmh)
        hear(100f)
        assertEquals("a leap nobody rides is on no screen", 20f, TourDeckOs.speed!!, 0f)
    }
}
