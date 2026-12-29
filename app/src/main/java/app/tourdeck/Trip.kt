package app.tourdeck

import android.content.Context
import android.location.Location
import android.os.SystemClock
import kotlin.math.roundToInt

/** Trip numbers, fed by the GPS fixes the Android Auto session already receives. Main thread only. */
object Trip {
    private const val MAX_ERROR_M = 30f
    private const val MOVING_KMH = 3
    private const val FASTEST_MPS = 70f
    private const val FRESH_MS = 5_000L
    private const val REST_MS = 10 * 60_000L
    private const val BREAK_AFTER_MS = 2 * 60 * 60_000L

    var metres = 0f
        private set
    var movingMs = 0L
        private set
    private var sinceBreakMs = 0L
    private var lastMovedAt = 0L
    private var speed = 0
    private var lastFixAt = 0L
    private var anchor: Location? = null
    private var fixes = 0
    private var loaded = false

    /** Null while GPS has nothing recent, so the panel never shows an old speed. */
    val speedKmh: Int?
        get() = if (lastFixAt != 0L && SystemClock.elapsedRealtime() - lastFixAt <= FRESH_MS) speed else null

    val averageKmh: Int
        get() = if (movingMs < 10_000) 0 else (metres / (movingMs / 1000f) * 3.6f).roundToInt()

    /** Driving time left before a break is due. Zero or less means it is due now. */
    val untilBreakMs: Long get() = BREAK_AFTER_MS - sinceBreakMs

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = prefs(context)
        metres = prefs.getFloat("metres", 0f)
        movingMs = prefs.getLong("movingMs", 0L)
    }

    fun reset(context: Context) {
        metres = 0f
        movingMs = 0L
        sinceBreakMs = 0L
        anchor = null
        save(context)
    }

    fun save(context: Context) {
        prefs(context).edit().putFloat("metres", metres).putLong("movingMs", movingMs).apply()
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
            metres += from.distanceTo(here)
            anchor = here
            val gap = now - lastFixAt
            if (gap in 1..10_000) {
                movingMs += gap
                sinceBreakMs += gap
            }
            lastMovedAt = now
        } else if (lastMovedAt != 0L && now - lastMovedAt >= REST_MS) {
            sinceBreakMs = 0L
        }
        lastFixAt = now
        if (++fixes % 10 == 0) save(context)
    }

    /** A move no car could make is GPS correcting itself, not distance driven. */
    private fun jumped(from: Location, to: Location): Boolean {
        val seconds = (to.elapsedRealtimeNanos - from.elapsedRealtimeNanos) / 1e9f
        return from.distanceTo(to) > FASTEST_MPS * seconds.coerceAtLeast(1f) + from.accuracy + to.accuracy
    }

    private fun prefs(context: Context) = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
}
