package app.tourdeck

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.tourdeck.utils.AppLog
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * [id] is only a name. [endedAt] is when the rider last moved. [fastest] is the highest speed of the dial in m/s, null for
 * trips from before it was recorded.
 */
data class TripRecord(
    val id: Long, val endedAt: Long, val metres: Float, val movingMs: Long, val startedAt: Long = id,
    val fastest: Float? = null,
) {
    /** From the first move to the last, with every stop and pause. */
    val elapsedMs: Long get() = (endedAt - startedAt).coerceAtLeast(0)
}
data class RoutePoint(val lat: Double, val lon: Double)
/** [metres] is how far into the trip the stop was. */
data class TripStop(val at: Long, val ms: Long, val metres: Float, val lat: Double, val lon: Double)
data class TripRoute(val points: List<RoutePoint>, val stops: List<TripStop>)
data class Fill(val at: Long, val odometerKm: Int, val litres: Double, val cost: Double, val full: Boolean, val id: Long = 0)

/** What is needed to go on after a start. [ride] is null when this database never had one. */
class StoredRide(val ride: Ride?, val newestId: Long, private val trips: Map<Long, Double>) {
    fun sumWithout(id: Long) = trips.filterKeys { it != id }.values.sum()
}

/**
 * The odometer, the open trip, past trips and fuel, kept on this phone. One thread does all the work, so a read sees
 * every earlier write.
 */
class TourStore private constructor(private val context: Context) :
    SQLiteOpenHelper(context, NAME, null, 2, DatabaseErrorHandler { db -> keepBroken(context, db) }) {

    /** The newest change could not be stored, for example because the phone is full. */
    @Volatile var failing = false
        private set

    /** The database was damaged once and began anew. The old file is still there. */
    val damaged: Boolean get() = context.getDatabasePath(BROKEN).exists()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE trips (id INTEGER PRIMARY KEY, ended INTEGER, metres REAL, moving INTEGER, started INTEGER, fastest REAL)")
        db.execSQL("CREATE TABLE points (trip INTEGER, at INTEGER, lat REAL, lon REAL)")
        db.execSQL("CREATE INDEX points_trip ON points (trip, at)")
        db.execSQL("CREATE TABLE stops (trip INTEGER, at INTEGER, ms INTEGER, metres REAL, lat REAL, lon REAL)")
        db.execSQL("CREATE TABLE fills (id INTEGER PRIMARY KEY, at INTEGER, odometer INTEGER, litres REAL, cost REAL, isfull INTEGER)")
        createRide(db)
    }

    /** Every change goes to the disk at once. Otherwise a phone that loses power forgets the last seconds, or minutes. */
    override fun onOpen(db: SQLiteDatabase) = db.execSQL("PRAGMA synchronous = FULL")

    /** Trips from before keep what they have. What nobody recorded stays empty. */
    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        db.execSQL("ALTER TABLE trips ADD COLUMN started INTEGER")
        db.execSQL("ALTER TABLE trips ADD COLUMN fastest REAL")
        createRide(db)
    }

    /** One row: the odometer and the open trip. */
    private fun createRide(db: SQLiteDatabase) = db.execSQL("CREATE TABLE ride (one INTEGER PRIMARY KEY CHECK (one = 1), " +
        "total REAL, trip INTEGER, started INTEGER, moved INTEGER, metres REAL, moving INTEGER, fastest REAL, " +
        "paused INTEGER, point INTEGER, lat REAL, lon REAL, restarted INTEGER)")

    /** Null when the database cannot be read now. Waits for the answer: nothing may be counted on top of a guess. */
    fun open(): StoredRide? = now { db ->
        val ride = db.rawQuery("SELECT total, trip, started, moved, metres, moving, fastest, paused, point, lat, lon, " +
            "restarted FROM ride", null).use {
            if (!it.moveToFirst()) null
            else Ride(it.getDouble(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getDouble(4), it.getLong(5),
                if (it.isNull(6)) null else it.getFloat(6), it.getInt(7) == 1, it.getLong(8), it.getDouble(9),
                it.getDouble(10), it.getInt(11) == 1)
        }
        val trips = db.rawQuery("SELECT id, metres FROM trips", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getDouble(1)) }
        }
        StoredRide(ride, trips.keys.maxOrNull() ?: 0L, trips)
    }

    /** Opens the file early and away from the main thread, so that [open] answers at once. */
    fun warmUp() = thread.execute {
        try { writableDatabase } catch (e: RuntimeException) { AppLog.e("TourStore: cannot open", e) }
    }

    fun saveRide(ride: Ride) = write { putRide(it, ride) }

    /** The route, the trip and the odometer move on together or not at all. */
    fun addPoint(ride: Ride, stop: TripStop?) = write { db ->
        db.insertOrThrow("points", null,
            values("trip" to ride.id, "at" to ride.pointAt, "lat" to ride.lat, "lon" to ride.lon))
        if (stop != null) db.insertOrThrow("stops", null, values("trip" to ride.id, "at" to stop.at, "ms" to stop.ms,
            "metres" to stop.metres, "lat" to stop.lat, "lon" to stop.lon))
        putRide(db, ride)
    }

    /** Moves the open trip to the history, or drops it, and stores [next] in the same step. False when that failed. */
    fun endTrip(trip: TripRecord, keep: Boolean, next: Ride): Boolean = now { db ->
        change(db) {
            if (keep) db.insertWithOnConflict("trips", null, values("id" to trip.id, "ended" to trip.endedAt,
                "metres" to trip.metres, "moving" to trip.movingMs, "started" to trip.startedAt,
                "fastest" to trip.fastest), SQLiteDatabase.CONFLICT_REPLACE)
            else drop(db, trip.id)
            putRide(db, next)
        }
        // To the disk before anyone hears that it is done. It is stored even if this fails.
        try {
            db.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
        } catch (e: RuntimeException) {
            AppLog.w("TourStore: no checkpoint")
        }
        true
    } ?: false

    /** The odometer does not know about this. */
    fun deleteTrip(id: Long) = write { drop(it, id) }

    private fun drop(db: SQLiteDatabase, id: Long) {
        val which = arrayOf(id.toString())
        db.delete("points", "trip = ?", which)
        db.delete("stops", "trip = ?", which)
        db.delete("trips", "id = ?", which)
    }

    private fun putRide(db: SQLiteDatabase, ride: Ride) {
        db.replaceOrThrow("ride", null, values("one" to 1, "total" to ride.total, "trip" to ride.id,
            "started" to ride.startedAt, "moved" to ride.movedAt, "metres" to ride.metres, "moving" to ride.movingMs,
            "fastest" to ride.fastest, "paused" to if (ride.paused) 1 else 0, "point" to ride.pointAt,
            "lat" to ride.lat, "lon" to ride.lon, "restarted" to if (ride.restarted) 1 else 0))
    }

    fun addFill(fill: Fill) = write {
        it.insertOrThrow("fills", null, values("at" to fill.at, "odometer" to fill.odometerKm,
            "litres" to fill.litres, "cost" to fill.cost, "isfull" to if (fill.full) 1 else 0))
    }

    fun deleteFill(id: Long) = write { it.delete("fills", "id = ?", arrayOf(id.toString())) }

    /** Newest first. */
    suspend fun trips(): List<TripRecord> = read(
        "SELECT id, ended, metres, moving, IFNULL(started, id) AS began, fastest FROM trips ORDER BY began DESC, id DESC"
    ) {
        TripRecord(it.getLong(0), it.getLong(1), it.getFloat(2), it.getLong(3), it.getLong(4),
            if (it.isNull(5)) null else it.getFloat(5))
    }

    suspend fun route(trip: Long) = TripRoute(
        read("SELECT lat, lon FROM points WHERE trip = $trip ORDER BY at") { RoutePoint(it.getDouble(0), it.getDouble(1)) },
        read("SELECT at, ms, metres, lat, lon FROM stops WHERE trip = $trip ORDER BY at") {
            TripStop(it.getLong(0), it.getLong(1), it.getFloat(2), it.getDouble(3), it.getDouble(4))
        })

    /** Oldest first, by odometer. */
    suspend fun fills(): List<Fill> =
        read("SELECT at, odometer, litres, cost, isfull, id FROM fills ORDER BY odometer") {
            Fill(it.getLong(0), it.getInt(1), it.getDouble(2), it.getDouble(3), it.getInt(4) == 1, it.getLong(5))
        }

    private fun write(work: (SQLiteDatabase) -> Unit) {
        thread.execute {
            // A full disk must never take the map down with it.
            try {
                again { writableDatabase.let { db -> change(db) { work(db) } } }
                failing = false
            } catch (e: RuntimeException) {
                failing = true
                AppLog.e("TourStore: not saved", e)
            }
        }
    }

    private inline fun change(db: SQLiteDatabase, work: () -> Unit) {
        db.beginTransaction()
        try {
            work()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    internal fun deleteRideForTest() = write { it.delete("ride", null, null) }

    /** For the few moments when the answer has to be known. Null when it failed. */
    private fun <T> now(work: (SQLiteDatabase) -> T): T? = thread.submit(Callable {
        try {
            again { work(writableDatabase) }.also { failing = false }
        } catch (e: RuntimeException) {
            failing = true
            AppLog.e("TourStore: failed", e)
            null
        }
    }).get()

    private suspend fun <T> read(sql: String, row: (Cursor) -> T): List<T> = withContext(dispatcher) {
        again { readableDatabase.rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(row(c)) } } }
    }

    /** Whoever finds the damage gets an error. The new database that replaces it then works at once. */
    private inline fun <T> again(work: () -> T): T {
        foundDamage = false
        return try { work() } catch (e: RuntimeException) { if (foundDamage) work() else throw e }
    }

    private fun values(vararg pairs: Pair<String, Any?>) = ContentValues().apply {
        for ((key, value) in pairs) when (value) {
            null -> putNull(key)
            is Long -> put(key, value)
            is Int -> put(key, value)
            is Float -> put(key, value)
            is Double -> put(key, value)
            else -> error(key)
        }
    }

    companion object {
        private const val NAME = "tourdeck.db"
        private const val BROKEN = "tourdeck.db.broken"

        /** Android would delete a damaged database without a word. Its trips may still be worth saving. */
        private fun keepBroken(context: Context, db: SQLiteDatabase) {
            AppLog.e("TourStore: the database is damaged")
            foundDamage = true
            try { db.close() } catch (_: RuntimeException) { }
            val file = context.getDatabasePath(NAME)
            val broken = context.getDatabasePath(BROKEN)
            file.renameTo(if (broken.exists()) context.getDatabasePath("$BROKEN-${System.currentTimeMillis()}") else broken)
            SQLiteDatabase.deleteDatabase(file)
        }

        private val thread = Executors.newSingleThreadExecutor()
        private val dispatcher = thread.asCoroutineDispatcher()
        /** Only touched on [thread], where all work happens. */
        private var foundDamage = false
        private var owner: Context? = null
        private var store: TourStore? = null

        @Synchronized fun get(context: Context): TourStore {
            val app = context.applicationContext
            store?.let { if (owner === app) return it }
            return TourStore(app).also { store = it; owner = app }
        }
    }
}
