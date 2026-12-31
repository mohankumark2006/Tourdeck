package app.tourdeck.os

import android.content.Context
import android.content.SharedPreferences

/**
 * Where the rider is being guided to, for the time after a crash: Android then forgets what the screens had saved. Only the
 * destination, only while the guidance runs, and only on this phone. Nothing about where the rider was. Main thread only.
 */
internal object RouteNote {
    private const val FILE = "route"
    /** A route of yesterday is no longer worth a question. */
    const val FRESH_MS = 12 * 60 * 60_000L

    /** Null while the phone has not been unlocked since it was switched on. */
    private fun prefs(context: Context): SharedPreferences? = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    } catch (_: IllegalStateException) {
        null
    }

    fun write(context: Context, to: Place) {
        prefs(context)?.edit()?.putString("name", to.name)?.putString("detail", to.detail)
            // As text: a float would move the place by a few metres.
            ?.putString("lat", to.point.lat.toString())?.putString("lng", to.point.lng.toString())
            ?.putLong("at", System.currentTimeMillis())?.apply()
    }

    fun clear(context: Context) {
        val prefs = prefs(context) ?: return
        if (prefs.all.isNotEmpty()) prefs.edit().clear().apply()
    }

    /** Null when there is none, when it is old, or when it cannot be read. */
    fun read(context: Context): Place? {
        val prefs = prefs(context) ?: return null
        return try {
            val lat = prefs.getString("lat", null)?.toDoubleOrNull() ?: return null
            val lng = prefs.getString("lng", null)?.toDoubleOrNull() ?: return null
            val age = System.currentTimeMillis() - prefs.getLong("at", 0L)
            if (age !in 0..FRESH_MS || lat !in -90.0..90.0 || lng !in -180.0..180.0) null
            else Place(prefs.getString("name", "").orEmpty(), prefs.getString("detail", "").orEmpty(), Point(lat, lng))
        } catch (_: ClassCastException) {
            null
        }
    }
}
