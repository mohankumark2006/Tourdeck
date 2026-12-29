package app.tourdeck

import android.content.Context
import android.location.Location

/** The odometer and the open trip, always stored together. [id] 0 means that no trip has begun. Speeds in m/s, times as GPS says. */
data class Ride(
    val total: Double = 0.0,
    val id: Long = 0L,
    val startedAt: Long = 0L,
    val movedAt: Long = 0L,
    val metres: Double = 0.0,
    val movingMs: Long = 0L,
    val fastest: Float? = null,
    val paused: Boolean = false,
    /** The newest point of the drawn route. Stored, because a stop can outlast the app. */
    val pointAt: Long = 0L,
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    /** The stored odometer was damaged beyond repair, and this one began again from 0. */
    val restarted: Boolean = false,
) {
    fun record() = TripRecord(id, movedAt, metres.toFloat(), movingMs, startedAt, fastest)

    fun point(): Location? = if (pointAt == 0L) null else Location("saved").apply {
        latitude = lat
        longitude = lon
    }
}

/**
 * A second copy in a file of its own, for when the database is damaged or the phone loses power. Up to batch 9 this was
 * the only place, so the first start after the update also takes the old values from here.
 */
internal class RideCopy(val ride: Ride, val total: Double?) {
    companion object {
        /** Null when there is none. [RideCopy.total] is null when it is from before the odometer. */
        fun read(context: Context): RideCopy? {
            val prefs = prefs(context)
            if (!prefs.contains("metres")) return null
            val total = if (prefs.contains("total")) Double.fromBits(prefs.getLong("total", 0L)) else null
            if (total != null && !(total.isFinite() && total >= 0)) return null
            val id = prefs.getLong("id", 0L)
            val pointAt = prefs.getLong("pointAt", 0L)
            return RideCopy(Ride(
                total ?: 0.0, id, prefs.getLong("startedAt", id), prefs.getLong("movedAt", pointAt),
                if (prefs.contains("exactMetres")) Double.fromBits(prefs.getLong("exactMetres", 0L))
                else prefs.getFloat("metres", 0f).toDouble(),
                prefs.getLong("movingMs", 0L), if (prefs.contains("fastest")) prefs.getFloat("fastest", 0f) else null,
                prefs.getBoolean("paused", false), pointAt, Double.fromBits(prefs.getLong("pointLat", 0L)),
                Double.fromBits(prefs.getLong("pointLon", 0L)), prefs.getBoolean("restarted", false),
            ), total)
        }

        fun write(context: Context, ride: Ride) {
            val edit = prefs(context).edit().putFloat("metres", ride.metres.toFloat())
                .putLong("exactMetres", ride.metres.toRawBits()).putLong("movingMs", ride.movingMs)
                .putLong("total", ride.total.toRawBits()).putLong("id", ride.id).putLong("startedAt", ride.startedAt)
                .putLong("movedAt", ride.movedAt).putBoolean("paused", ride.paused).putLong("pointAt", ride.pointAt)
                .putLong("pointLat", ride.lat.toRawBits()).putLong("pointLon", ride.lon.toRawBits())
                .putBoolean("restarted", ride.restarted)
            if (ride.fastest == null) edit.remove("fastest") else edit.putFloat("fastest", ride.fastest)
            edit.apply()
        }

        private fun prefs(context: Context) = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
    }
}
