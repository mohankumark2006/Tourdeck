package app.tourdeck

import android.content.Context
import android.location.Location
import app.tourdeck.utils.AppLog

/** A way of [trip] that nobody recorded, because the app was not running. */
data class Gap(val trip: Long, val from: Long, val to: Long)

/**
 * Remembers over the end of the process whether a trip was being recorded, so that a recording that Android cut off can go
 * on, and the rider can be told what is missing. What is missing is never made up. Main thread only.
 */
internal object Recording {
    private const val ON = "on"
    private const val DASHBOARD = "dashboard"
    private const val TRIP = "trip"
    private const val FROM = "from"
    private const val TO = "to"
    private const val SEEN = "seen"
    /** Closer to where it ended, hardly any way is missing: the phone lay at home, or came back at once. */
    private const val MISSED_M = 500f

    private var known = false
    private var on = false
    private var dashboard = false

    /** The process before this one ended while it recorded, and no place has come since. */
    private var cutOff = false
    /** It was the dashboard that recorded, not only a Self Auto session. */
    private var byDashboard = false

    private fun prefs(context: Context) = context.getSharedPreferences("recording", Context.MODE_PRIVATE)

    private fun read(context: Context) {
        if (known) return
        known = true
        val prefs = prefs(context)
        on = prefs.getBoolean(ON, false)
        dashboard = prefs.getBoolean(DASHBOARD, false)
        cutOff = on
        byDashboard = on && dashboard
    }

    /** Whether Android may go on with it by itself after it ended the process. */
    fun canGoOn(context: Context): Boolean {
        read(context)
        return byDashboard
    }

    fun note(context: Context, recording: Boolean, forDashboard: Boolean) {
        read(context)
        // From here on it is this process that records, or the rider who ended it.
        byDashboard = false
        if (recording == on && forDashboard == dashboard) return
        on = recording
        dashboard = forDashboard
        prefs(context).edit().putBoolean(ON, on).putBoolean(DASHBOARD, dashboard).apply()
    }

    /** A paused trip, or none, can miss nothing. */
    fun missesNothing() { cutOff = false }

    /** The first usable place after a start. [before] is the trip as it was stored. */
    fun onPlace(context: Context, before: Ride, here: Location) {
        read(context)
        if (!cutOff) return
        cutOff = false
        val last = before.point() ?: return
        if (before.id == 0L || last.distanceTo(here) < MISSED_M) return
        AppLog.i("Recording: a part of the trip is missing")
        prefs(context).edit().putLong(TRIP, before.id).putLong(FROM, before.movedAt).putLong(TO, here.time)
            .putBoolean(SEEN, false).apply()
    }

    /** The newest gap of the open trip. */
    fun gap(context: Context): Gap? {
        val prefs = prefs(context)
        val trip = prefs.getLong(TRIP, 0L)
        return if (trip == 0L || trip != Trip.id) null else Gap(trip, prefs.getLong(FROM, 0L), prefs.getLong(TO, 0L))
    }

    fun unseen(context: Context) = gap(context) != null && !prefs(context).getBoolean(SEEN, true)

    fun onSeen(context: Context) {
        if (unseen(context)) prefs(context).edit().putBoolean(SEEN, true).apply()
    }

    /** For tests: as after the end of the process. */
    internal fun forget() {
        known = false
        on = false
        dashboard = false
        cutOff = false
        byDashboard = false
    }
}
