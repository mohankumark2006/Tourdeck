package app.tourdeck

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.tourdeck.utils.AppLog
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/** A trip is named by the moment it began. */
data class TripRecord(val id: Long, val endedAt: Long, val metres: Float, val movingMs: Long)
data class RoutePoint(val lat: Double, val lon: Double)
/** [metres] is how far into the trip the stop was. */
data class TripStop(val at: Long, val ms: Long, val metres: Float, val lat: Double, val lon: Double)
data class TripRoute(val points: List<RoutePoint>, val stops: List<TripStop>)
data class Fill(val at: Long, val odometerKm: Int, val litres: Double, val cost: Double, val full: Boolean, val id: Long = 0)

/** Past trips and fuel, kept on this phone. One thread does all the work, so a read sees every earlier write. */
class TourStore private constructor(context: Context) : SQLiteOpenHelper(context, "tourdeck.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE trips (id INTEGER PRIMARY KEY, ended INTEGER, metres REAL, moving INTEGER)")
        db.execSQL("CREATE TABLE points (trip INTEGER, at INTEGER, lat REAL, lon REAL)")
        db.execSQL("CREATE INDEX points_trip ON points (trip, at)")
        db.execSQL("CREATE TABLE stops (trip INTEGER, at INTEGER, ms INTEGER, metres REAL, lat REAL, lon REAL)")
        db.execSQL("CREATE TABLE fills (id INTEGER PRIMARY KEY, at INTEGER, odometer INTEGER, litres REAL, cost REAL, isfull INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    fun addPoint(trip: Long, at: Long, lat: Double, lon: Double) = write {
        it.insertOrThrow("points", null, values("trip" to trip, "at" to at, "lat" to lat, "lon" to lon))
    }

    fun addStop(trip: Long, stop: TripStop) = write {
        it.insertOrThrow("stops", null, values("trip" to trip, "at" to stop.at, "ms" to stop.ms,
            "metres" to stop.metres, "lat" to stop.lat, "lon" to stop.lon))
    }

    fun finishTrip(trip: TripRecord) = write {
        it.insertWithOnConflict("trips", null, values("id" to trip.id, "ended" to trip.endedAt,
            "metres" to trip.metres, "moving" to trip.movingMs), SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteTrip(id: Long) = write { db ->
        val which = arrayOf(id.toString())
        db.delete("points", "trip = ?", which)
        db.delete("stops", "trip = ?", which)
        db.delete("trips", "id = ?", which)
    }

    fun addFill(fill: Fill) = write {
        it.insertOrThrow("fills", null, values("at" to fill.at, "odometer" to fill.odometerKm,
            "litres" to fill.litres, "cost" to fill.cost, "isfull" to if (fill.full) 1 else 0))
    }

    fun deleteFill(id: Long) = write { it.delete("fills", "id = ?", arrayOf(id.toString())) }

    /** Newest first. */
    suspend fun trips(): List<TripRecord> = read("SELECT id, ended, metres, moving FROM trips ORDER BY id DESC") {
        TripRecord(it.getLong(0), it.getLong(1), it.getFloat(2), it.getLong(3))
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

    private fun write(change: (SQLiteDatabase) -> Unit) {
        thread.execute {
            // A full disk must never take the map down with it.
            try { change(writableDatabase) } catch (e: RuntimeException) { AppLog.e("TourStore: not saved", e) }
        }
    }

    private suspend fun <T> read(sql: String, row: (Cursor) -> T): List<T> = withContext(dispatcher) {
        readableDatabase.rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }
    }

    private fun values(vararg pairs: Pair<String, Any>) = ContentValues().apply {
        for ((key, value) in pairs) when (value) {
            is Long -> put(key, value)
            is Int -> put(key, value)
            is Float -> put(key, value)
            is Double -> put(key, value)
            else -> error(key)
        }
    }

    companion object {
        private val thread = Executors.newSingleThreadExecutor()
        private val dispatcher = thread.asCoroutineDispatcher()
        private var owner: Context? = null
        private var store: TourStore? = null

        @Synchronized fun get(context: Context): TourStore {
            val app = context.applicationContext
            store?.let { if (owner === app) return it }
            return TourStore(app).also { store = it; owner = app }
        }
    }
}
