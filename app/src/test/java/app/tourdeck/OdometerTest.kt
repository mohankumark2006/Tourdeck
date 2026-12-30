package app.tourdeck

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.location.Location
import android.os.SystemClock
import android.view.View
import android.widget.ListView
import android.widget.TextView
import app.tourdeck.location.GpsLocation
import app.tourdeck.os.DeckSettings
import app.tourdeck.os.DistanceUnit
import app.tourdeck.os.OdometerState
import app.tourdeck.os.SpeedUnit
import app.tourdeck.os.TourDeckOs
import app.tourdeck.os.TripState
import app.tourdeck.os.rideDistance
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** What is stored, and what is left of it after everything that can go wrong. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class OdometerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val store get() = TourStore.get(context)
    private val copy get() = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
    private var lat = 12.97

    @Before fun fresh() {
        ShadowSystemClock.advanceBy(TestClock.later())
        Trip.forget()
        TourDeckOs.host = TourHost(context)
    }

    /** 16.6 m a second, about 60 km/h, by the same way as a real fix. */
    private fun ride(seconds: Int, kmh: Float = 60f) = repeat(seconds) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        lat += 0.00015 * kmh / 60
        GpsLocation.toTourDeck(context, Location("gps").apply {
            latitude = lat; longitude = 77.59; speed = kmh / 3.6f; accuracy = 5f
            time = 1_800_000_000_000 + SystemClock.elapsedRealtime()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
    }

    /** As when Android ends the process: nobody gets to say goodbye. What the store thread has begun is done. */
    private fun kill() {
        trips()
        Trip.forget()
        Trip.load(context)
    }

    private fun trips() = runBlocking { store.trips() }
    private fun database() = context.getDatabasePath("tourdeck.db")

    @Test fun aNewPhoneBeginsAtZero() {
        Trip.load(context)
        assertEquals(0.0, Trip.totalMetres, 0.0)
        assertEquals(OdometerState.Ok, Trip.odometer(context))
        assertEquals(TripState.Ready, Trip.state)
        assertNull(Trip.current())
    }

    @Test fun aKilledAppGoesOnWithTheSameTrip() {
        ride(301)
        val before = Trip.current()!!
        val total = Trip.totalMetres
        kill()
        assertEquals("at most the last 50 m are missing", total, Trip.totalMetres, 50.0)
        assertTrue(Trip.totalMetres <= total)
        assertEquals(before.id, Trip.id)
        assertEquals(before.startedAt, Trip.current()!!.startedAt)
        assertEquals(before.metres, Trip.metres, 50f)
        assertEquals(before.movingMs.toFloat(), Trip.movingMs.toFloat(), 4_000f)
        assertEquals(60f, before.fastest!! * 3.6f, 0.1f)
        assertEquals(TripState.Riding, Trip.state)
        val metres = Trip.metres
        lat += 0.5
        ride(11)
        assertEquals("the way while it was closed is not made up", metres + 166, Trip.metres, 2f)
        assertEquals("one trip and one odometer", Trip.metres.toDouble(), Trip.totalMetres, 0.5)
    }

    @Test fun everyChangeGoesToTheDiskAtOnce() {
        val level = store.writableDatabase.rawQuery("PRAGMA synchronous", null).use { it.moveToFirst(); it.getInt(0) }
        assertEquals("2 is FULL", 2, level)
    }

    @Test fun aStopIsStoredAtOnce() {
        ride(14)
        ride(1, kmh = 0f)
        val total = Trip.totalMetres
        kill()
        assertEquals(total, Trip.totalMetres, 0.0)
    }

    @Test fun startingByHandAndByRiding() {
        Trip.start(context)
        assertEquals(TripState.Riding, Trip.state)
        val id = Trip.id
        Trip.start(context)
        assertEquals("one trip only", id, Trip.id)
        ride(61)
        assertEquals(id, Trip.id)
        assertTrue(Trip.reset(context))
        assertEquals(TripState.Ready, Trip.state)
        ride(3)
        assertEquals(TripState.Riding, Trip.state)
        assertTrue(Trip.id > id)
    }

    @Test fun aPausedTripCountsNothingUntilItIsResumed() {
        ride(61)
        Trip.pause(context)
        val metres = Trip.metres
        val total = Trip.totalMetres
        ride(120)
        assertEquals(metres, Trip.metres, 0f)
        assertEquals(total, Trip.totalMetres, 0.0)
        assertEquals("the dial goes on", 60f, TourDeckOs.speed!! * 3.6f, 0.1f)
        kill()
        assertEquals("still paused after the app was closed", TripState.Paused, Trip.state)
        ride(10)
        assertEquals(metres, Trip.metres, 0f)
        Trip.resume(context)
        ride(11)
        assertEquals("without the way during the pause", metres + 166, Trip.metres, 2f)
    }

    @Test fun finishingSavesEverythingThatWasMeasured() {
        ride(61)
        ride(120, kmh = 0f)
        ride(30, kmh = 90f)
        val total = Trip.totalMetres
        assertTrue(Trip.reset(context))
        val trip = trips().single()
        assertEquals(995f + 747f, trip.metres, 15f)
        assertEquals(90_000f, trip.movingMs.toFloat(), 1_500f)
        assertEquals("with the stop", 209_000f, trip.elapsedMs.toFloat(), 2_000f)
        assertEquals(90f, trip.fastest!! * 3.6f, 0.1f)
        kill()
        assertEquals(TripState.Ready, Trip.state)
        assertEquals("the odometer is not saved twice", total, Trip.totalMetres, 0.0)
        assertEquals(listOf(trip), trips())
    }

    @Test fun resettingAndDeletingLeaveTheOdometer() {
        ride(61)
        Trip.reset(context)
        ride(61)
        val total = Trip.totalMetres
        val dropped = Trip.id
        assertTrue(Trip.discard(context))
        assertEquals(TripState.Ready, Trip.state)
        assertEquals("not kept", 1, trips().size)
        assertEquals("nor its route", 0, runBlocking { store.route(dropped) }.points.size)
        trips().forEach { store.deleteTrip(it.id) }
        assertEquals(emptyList<TripRecord>(), trips())
        assertEquals(total, Trip.totalMetres, 0.0)
        kill()
        assertEquals(total, Trip.totalMetres, 0.0)
    }

    @Test fun theNewestTripIsFirstAndNoTwoShareAName() {
        repeat(3) { ride(40); Trip.reset(context) }
        val trips = trips()
        assertEquals(3, trips.size)
        assertEquals(trips.sortedByDescending { it.startedAt }, trips)
        // The clock of the phone goes back by years.
        store.endTrip(TripRecord(9, 5_000, 900f, 60_000, 1_000), true, Ride(total = Trip.totalMetres))
        assertEquals(1_000L, trips().last().startedAt)
        kill()
        Trip.start(context)
        assertTrue(trips().none { it.id == Trip.id })
    }

    @Test fun aTripThatCannotBeSavedStaysOpen() {
        ride(61)
        val metres = Trip.metres
        val blocked = SQLiteDatabase.openDatabase(database().path, null, SQLiteDatabase.OPEN_READWRITE)
        trips()
        blocked.execSQL("CREATE TRIGGER full BEFORE INSERT ON trips BEGIN SELECT RAISE(ABORT, 'full'); END")
        blocked.close()
        assertFalse(Trip.reset(context))
        assertEquals(metres, Trip.metres, 0f)
        assertEquals(TripState.Riding, Trip.state)
        assertEquals(OdometerState.NotSaved, Trip.odometer(context))
        assertEquals(emptyList<TripRecord>(), trips())
        ride(5)
        Trip.save(context)
        trips()
        assertEquals("the next saving works", OdometerState.Ok, Trip.odometer(context))
    }

    /** Batch 9 kept the numbers in a preferences file, and trips without a start of their own and a highest speed. */
    @Test fun theOldOdometerAndTripsComeAlong() {
        val old = SQLiteDatabase.openOrCreateDatabase(database().also { it.parentFile!!.mkdirs() }, null)
        old.execSQL("CREATE TABLE trips (id INTEGER PRIMARY KEY, ended INTEGER, metres REAL, moving INTEGER)")
        old.execSQL("CREATE TABLE points (trip INTEGER, at INTEGER, lat REAL, lon REAL)")
        old.execSQL("CREATE TABLE stops (trip INTEGER, at INTEGER, ms INTEGER, metres REAL, lat REAL, lon REAL)")
        old.execSQL("CREATE TABLE fills (id INTEGER PRIMARY KEY, at INTEGER, odometer INTEGER, litres REAL, cost REAL, isfull INTEGER)")
        old.execSQL("INSERT INTO trips VALUES (1000, 61000, 7000, 50000)")
        old.version = 1
        old.close()
        copy.edit().putFloat("metres", 1500f).putLong("movingMs", 90_000).putLong("id", 200_000)
            .putLong("pointAt", 290_000).putLong("total", 24_100.5.toRawBits()).commit()
        Trip.load(context)
        assertEquals(24_100.5, Trip.totalMetres, 0.0)
        assertEquals(TripRecord(200_000, 290_000, 1500f, 90_000), Trip.current())
        assertEquals(listOf(TripRecord(1000, 61_000, 7000f, 50_000, 1000, null)), trips())
        kill()
        assertEquals(24_100.5, Trip.totalMetres, 0.0)
        ride(20)
        assertNull("the highest speed since the update is not that of the trip", Trip.current()!!.fastest)
    }

    @Test fun beforeThereWasAnOdometerItIsTheSumOfTheTrips() {
        store.endTrip(TripRecord(1000, 2000, 7000f, 50_000), true, Ride())
        store.deleteRideForTest()
        copy.edit().clear().putFloat("metres", 1500f).putLong("id", 5000).commit()
        Trip.load(context)
        assertEquals(8500.0, Trip.totalMetres, 0.0)
    }

    @Test fun afterAPowerCutTheNewerCopyCounts() {
        ride(61)
        trips()
        copy.edit().putLong("total", (Trip.totalMetres + 120).toRawBits()).commit()
        val total = Trip.totalMetres
        kill()
        assertEquals(total + 120, Trip.totalMetres, 0.01)
    }

    @Test fun aDamagedDatabaseIsKeptAndTheOdometerComesFromTheCopy() {
        ride(61)
        Trip.save(context)
        trips()
        val total = Trip.totalMetres
        store.close()
        database().writeText("this is not a database, ".repeat(400))
        kill()
        assertEquals(total, Trip.totalMetres, 0.0)
        assertEquals(OdometerState.Ok, Trip.odometer(context))
        assertTrue("and says that old trips are gone", store.damaged)
        ride(20)
        kill()
        assertTrue("and goes on being stored", Trip.totalMetres > total)
    }

    @Test fun withBothCopiesGoneItSaysThatItBeganAgain() {
        ride(61)
        trips()
        store.close()
        database().writeText("this is not a database, ".repeat(400))
        copy.edit().clear().commit()
        kill()
        assertEquals(0.0, Trip.totalMetres, 0.0)
        assertEquals(OdometerState.Restarted, Trip.odometer(context))
        ride(20)
        Trip.reset(context)
        kill()
        assertEquals("for good", OdometerState.Restarted, Trip.odometer(context))
    }

    @Test fun anUnreadableOdometerIsUnknownAndNothingIsLost() {
        ride(61)
        trips()
        val total = Trip.totalMetres
        store.close()
        copy.edit().clear().commit()
        val file = database()
        val away = java.io.File(file.path + ".away")
        listOf("-wal", "-shm", "-journal").forEach { java.io.File(file.path + it).delete() }
        assertTrue(file.renameTo(away))
        assertTrue("a folder in its place cannot be opened", file.mkdir())
        Trip.forget()
        Trip.load(context)
        assertEquals(OdometerState.Unavailable, Trip.odometer(context))
        ride(11)
        assertEquals("counted meanwhile", 166f, Trip.metres, 2f)
        assertTrue(file.delete() && away.renameTo(file))
        ride(31)
        assertEquals(OdometerState.Ok, Trip.odometer(context))
        assertEquals(total + 41 * 16.6, Trip.totalMetres, 60.0)
    }

    @Test fun aResetOfTheSettingsTouchesNothingThatWasRidden() {
        ride(100)
        Trip.save(context)
        assertTrue(Trip.reset(context))
        ride(60)
        Trip.save(context)
        val total = Trip.totalMetres
        val open = Trip.metres
        val trips = runBlocking { store.trips() }
        assertTrue(total > 2000 && open > 500 && trips.isNotEmpty())
        SpeedAlert.setLimit(context, 80)
        DeckSettings.speedUnit.choose(context, SpeedUnit.Mph)
        DeckSettings.distanceUnit.choose(context, DistanceUnit.Miles)
        assertTrue(TourPanel.distance(open).endsWith(" mi"))

        DeckSettings.reset(context)

        assertTrue(TourPanel.distance(open).endsWith(" km"))
        Trip.forget()
        Trip.load(context)
        assertEquals(total, Trip.totalMetres, 0.0)
        assertEquals(open, Trip.metres, 0f)
        assertEquals(trips.map { it.metres }, runBlocking { store.trips() }.map { it.metres })
        assertEquals("a warning is no matter of taste", 80, SpeedAlert.limit(context))
        SpeedAlert.setLimit(context, 0)
    }

    @Test fun everyScreenHasTheSameNumbers() {
        ride(100)
        val dashboard = TourDeckOs.host.trip()
        assertEquals(Trip.metres, dashboard.metres, 0f)
        assertEquals(Trip.totalMetres, dashboard.totalMetres, 0.0)
        assertEquals("the panel beside Android Auto", rideDistance(dashboard.metres.toDouble()), TourPanel.distance(Trip.metres))
        // Two screens ask and one of them saves, again and again: nothing is counted by that.
        val total = Trip.totalMetres
        repeat(50) { TourDeckOs.host.trip(); TourHost(context).onDashboardStopped(); Trip.load(context) }
        assertEquals(total, Trip.totalMetres, 0.0)
        assertEquals(total, store.open()!!.ride!!.total, 0.0)
    }

    @Test fun theTripsPageShowsAndEndsTheOpenTrip() {
        ride(100)
        val screen = Robolectric.buildActivity(TripsActivity::class.java).setup().get()
        fun text(id: Int) = screen.findViewById<TextView>(id).text.toString()
        fun shown(id: Int) = screen.findViewById<View>(id).visibility == View.VISIBLE
        fun settle() { trips(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); trips(); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        settle()
        assertEquals(1, screen.findViewById<ListView>(R.id.td_trips).count)
        assertTrue(text(R.id.td_trip_numbers), text(R.id.td_trip_numbers).startsWith("1.6 km · 1 min"))
        assertTrue(text(R.id.td_trip_more), text(R.id.td_trip_more).endsWith("fastest 60 km/h"))
        assertTrue(text(R.id.td_odometer_line), text(R.id.td_odometer_line).contains("not the vehicle's own odometer"))
        assertTrue(shown(R.id.td_pause) && shown(R.id.td_finish) && shown(R.id.td_reset) && !shown(R.id.td_delete))
        screen.findViewById<View>(R.id.td_pause).performClick()
        settle()
        assertEquals(TripState.Paused, Trip.state)
        assertEquals("Resume", text(R.id.td_pause))
        screen.findViewById<View>(R.id.td_reset).performClick()
        assertTrue("only asks", Trip.metres > 1000)
        screen.finish()
    }
}
