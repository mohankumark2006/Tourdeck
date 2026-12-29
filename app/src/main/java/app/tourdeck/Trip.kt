package app.tourdeck

import android.content.Context
import android.location.Location
import android.os.SystemClock
import app.tourdeck.os.SpeedUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Trip numbers, fed by the GPS fixes the Android Auto session already receives. Main thread only. */
object Trip {
    private const val MAX_ERROR_M = 30f
    private const val MOVING_KMH = 3
    private const val FASTEST_MPS = 70f
    private const val FRESH_MS = 5_000L
    private const val REST_MS = 10 * 60_000L
    private const val BREAK_AFTER_MS = 2 * 60 * 60_000L
    private const val POINT_GAP_M = 50f
    private const val STOP_MS = 5 * 60_000L
    private const val STOP_RADIUS_M = 500f
    private const val WORTH_KEEPING_M = 500f

    /** When this trip first moved, or 0 before that. */
    var id = 0L
        private set

    var metres = 0f
        private set
    var movingMs = 0L
        private set

    /** The software odometer: every metre any trip counted. A new trip does not clear it. */
    var totalMetres = 0.0
        private set
    private var sinceBreakMs = 0L
    private var lastMovedAt = 0L
    private var speed = 0
    private var lastFixAt = 0L
    private var anchor: Location? = null
    private var fixes = 0
    private var loaded = false
    // The newest point of the drawn route. GPS time, because a stop can outlast the app.
    private var point: Location? = null
    private var pointAt = 0L

    /** As the trip counts it. What the rider sees is [app.tourdeck.os.TourDeckOs.speed]. Null while GPS has nothing recent. */
    val speedKmh: Int?
        get() = if (lastFixAt != 0L && SystemClock.elapsedRealtime() - lastFixAt <= FRESH_MS) speed else null

    /** In m/s. */
    val average: Float get() = average(metres, movingMs)
    val averageKmh: Int get() = SpeedUnit.Kmh.of(average)

    /** In m/s. The first seconds would only give a wild number. */
    fun average(metres: Float, movingMs: Long) = if (movingMs < 10_000) 0f else metres / (movingMs / 1000f)

    /** Driving time left before a break is due. Zero or less means it is due now. */
    val untilBreakMs: Long get() = BREAK_AFTER_MS - sinceBreakMs

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = prefs(context)
        metres = prefs.getFloat("metres", 0f)
        movingMs = prefs.getLong("movingMs", 0L)
        id = prefs.getLong("id", 0L)
        pointAt = prefs.getLong("pointAt", 0L)
        if (prefs.contains("total")) totalMetres = Double.fromBits(prefs.getLong("total", 0L))
        else startTotal(context)
        if (pointAt != 0L) point = Location("saved").apply {
            latitude = Double.fromBits(prefs.getLong("pointLat", 0L))
            longitude = Double.fromBits(prefs.getLong("pointLon", 0L))
        }
    }

    /** The first time only: what was ridden before there was an odometer. */
    private fun startTotal(context: Context) {
        totalMetres = metres.toDouble()
        val counted = id
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            totalMetres += TourStore.get(app).trips().filter { it.id != counted }.sumOf { it.metres.toDouble() }
            save(app)
        }
    }

    /** The trip being driven, in the same form as past ones. */
    fun current(): TripRecord? = if (id == 0L) null else TripRecord(id, pointAt, metres, movingMs)

    /** Ends this trip, keeping it in the history unless it went nowhere, and starts from zero. */
    fun reset(context: Context) {
        load(context)
        current()?.let {
            val store = TourStore.get(context)
            if (metres >= WORTH_KEEPING_M) store.finishTrip(it) else store.deleteTrip(it.id)
        }
        id = 0L
        point = null
        pointAt = 0L
        metres = 0f
        movingMs = 0L
        sinceBreakMs = 0L
        anchor = null
        save(context)
    }

    fun save(context: Context) {
        prefs(context).edit().putFloat("metres", metres).putLong("movingMs", movingMs)
            .putLong("total", totalMetres.toRawBits()).putLong("id", id).putLong("pointAt", pointAt)
            .putLong("pointLat", (point?.latitude ?: 0.0).toRawBits())
            .putLong("pointLon", (point?.longitude ?: 0.0).toRawBits())
            .apply()
    }

    fun onLocation(context: Context, here: Location) {
        load(context)
        // Weak fixes would make the distance drift while parked.
        if (!here.hasAccuracy() || here.accuracy > MAX_ERROR_M) return
        val now = SystemClock.elapsedRealtime()
        speed = if (here.hasSpeed()) (here.speed * 3.6f).roundToInt() else 0
        val from = anchor
        if (from == null || jumped(from, here)) {
            anchor = here
        } else if (speed > MOVING_KMH) {
            val moved = from.distanceTo(here)
            metres += moved
            totalMetres += moved
            anchor = here
            val gap = now - lastFixAt
            if (gap in 1..10_000) {
                movingMs += gap
                sinceBreakMs += gap
            }
            lastMovedAt = now
            record(context, here)
        } else if (lastMovedAt != 0L && now - lastMovedAt >= REST_MS) {
            sinceBreakMs = 0L
        }
        lastFixAt = now
        if (++fixes % 10 == 0) save(context)
    }

    /** Adds to the route. Staying near one place for a while before moving on was a stop. */
    private fun record(context: Context, here: Location) {
        val at = here.time
        val store = TourStore.get(context)
        if (id == 0L) id = at
        point?.let { last ->
            val away = last.distanceTo(here)
            if (away < POINT_GAP_M) return
            if (at - pointAt >= STOP_MS && away < STOP_RADIUS_M) {
                store.addStop(id, TripStop(pointAt, at - pointAt, metres, last.latitude, last.longitude))
            }
        }
        point = here
        pointAt = at
        store.addPoint(id, at, here.latitude, here.longitude)
    }

    /** A move no car could make is GPS correcting itself, not distance driven. */
    private fun jumped(from: Location, to: Location): Boolean {
        val seconds = (to.elapsedRealtimeNanos - from.elapsedRealtimeNanos) / 1e9f
        return from.distanceTo(to) > FASTEST_MPS * seconds.coerceAtLeast(1f) + from.accuracy + to.accuracy
    }

    private fun prefs(context: Context) = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
}
