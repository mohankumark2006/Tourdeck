package app.tourdeck

import android.location.Location
import kotlin.math.abs

/**
 * Decides which way between two GPS places was really ridden. Distance is always the way between places, never speed
 * times time; the speed only says whether the rider moves and whether a move is possible. What was not measured is
 * not counted. Limits and reasons: TOUR_DECK_ODOMETER.md.
 */
internal class RideDistance {
    /** A place that was accepted. [metres] and [ms] were ridden to get there, both 0 while standing. */
    class Step(val metres: Float, val ms: Long)

    private class Place(val location: Location, val at: Long, val speed: Float?) {
        val error get() = location.accuracy
    }

    /** Up to here everything is counted. */
    private var counted: Place? = null
    /** The newest accepted place. Newer than [counted] only while a phone without a GPS speed may be standing. */
    private var last: Place? = null
    private var doubted: Place? = null
    private var newest = 0L

    /** Null when this fix is not usable. [now] is the time since the phone was started. */
    fun next(fix: Location, now: Long): Step? {
        val at = if (fix.elapsedRealtimeNanos > 0) minOf(fix.elapsedRealtimeNanos / 1_000_000, now) else now
        // Late ones, and the same one again.
        if (!usable(fix) || now - at > OLD_FIX_MS || at <= newest) return null
        newest = at
        // The same object is on its way to other parts of the app.
        val here = Place(Location(fix), at, fix.speed.takeIf { fix.hasSpeed() && it.isFinite() && it in 0f..FASTEST })
        val from = last
        if (from == null || at - from.at > GAP_MS) return startAt(here)
        if (leaps(from, here)) {
            // One wrong place is dropped. A second one near it means that the rider is there; the leap itself is not a way.
            val before = doubted
            doubted = here
            if (before == null || at - before.at > GAP_MS || leaps(before, here)) return null
            startAt(before)
        }
        doubted = null
        val start = counted ?: return startAt(here)
        val metres = start.location.distanceTo(here.location)
        val moving = if (here.speed != null) here.speed >= slowest(fix) else metres > start.error + here.error
        return when {
            // The receiver says that it moves but repeats the old place.
            moving && metres == 0f -> null
            moving -> {
                startAt(here)
                Step(metres, at - start.at)
            }
            // Standing. The start goes along, so drift adds nothing, now or when setting off again.
            here.speed != null || at - start.at >= GAP_MS -> startAt(here)
            // No speed, and the move is within the error: wait whether it grows.
            else -> {
                last = here
                Step(0f, 0)
            }
        }
    }

    private fun startAt(place: Place): Step {
        counted = place
        last = place
        doubted = null
        return Step(0f, 0)
    }

    private fun usable(fix: Location) = fix.latitude.isFinite() && fix.longitude.isFinite() &&
        abs(fix.latitude) <= 90 && abs(fix.longitude) <= 180 &&
        // A receiver without a place sends 0, 0.
        (fix.latitude != 0.0 || fix.longitude != 0.0) &&
        fix.hasAccuracy() && fix.accuracy.isFinite() && fix.accuracy in 0f..MAX_ERROR_M

    /** Where GPS is less sure of its speed, a parked bike seems to move faster. */
    private fun slowest(fix: Location): Float {
        val error = if (fix.hasSpeedAccuracy()) fix.speedAccuracyMetersPerSecond else 0f
        return if (error.isFinite()) error.coerceIn(MOVING, MOVING_UNSURE) else MOVING_UNSURE
    }

    private fun leaps(from: Place, to: Place): Boolean {
        val seconds = ((to.at - from.at) / 1000f).coerceAtLeast(1f)
        // Between two reports the rider can have been faster than at both, but only by speeding up and braking again.
        val possible = if (from.speed == null || to.speed == null) FASTEST * seconds
            else minOf(FASTEST * seconds, (maxOf(from.speed, to.speed) + HARD * seconds / 4) * seconds + SLACK_M)
        return from.location.distanceTo(to.location) > possible + from.error + to.error
    }

    private companion object {
        const val MAX_ERROR_M = 30f
        /** After a longer silence nobody knows which way was ridden, so counting starts anew. */
        const val GAP_MS = 10_000L
        const val OLD_FIX_MS = 10_000L
        /** In m/s, as for the dial: nothing on the road is faster. */
        const val FASTEST = 110f
        /** Hard acceleration kept up for seconds, in m/s². */
        const val HARD = 4f
        /** For one second of the hardest braking or acceleration, 16 m/s². */
        const val SLACK_M = 16f
        /** 3.5 km/h, and at most 5.4 km/h where GPS is unsure of the speed. */
        const val MOVING = 3.5f / 3.6f
        const val MOVING_UNSURE = 1.5f
    }
}
