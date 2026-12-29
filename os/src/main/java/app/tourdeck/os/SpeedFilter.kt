package app.tourdeck.os

import kotlin.math.abs

/**
 * Decides which GPS speeds to believe. The receiver already smooths its speed, so nothing is averaged here and nothing
 * comes late: a good value passes unchanged, a bad one is left out. All speeds in m/s.
 */
internal class SpeedFilter {
    /** When the last speed was believed. Distances for [next] count from there. */
    var at = 0L
        private set
    private var believed: Float? = null
    private var doubted: Float? = null
    private var moving = false

    /**
     * [speed] is null when the fix has none, [speedError] when GPS does not say how good it is. [movedMetres] is the way
     * since [at], and [error] what both places may be off. Returns the speed, or null for "this fix does not tell".
     */
    fun next(speed: Float?, movedMetres: Float, error: Float, atMs: Long, speedError: Float? = null): Float? {
        val seconds = (atMs - at) / 1000f
        if (at == 0L || seconds !in 0f..FORGET_S) {
            believed = null
            doubted = null
            at = atMs
            if (!usable(speed, speedError)) return null
        }
        val value = when {
            usable(speed, speedError) -> speed!!
            // No usable speed: distance over time, but only where the move is bigger than the GPS error.
            seconds > 0 && movedMetres > error -> (movedMetres / seconds).takeIf { it <= FASTEST } ?: return null
            // Some receivers leave the speed out while standing. That is only sure once a ride would have shown.
            speed == null && seconds > 0 && error / seconds <= HIDDEN -> 0f
            else -> return null
        }
        val old = believed
        if (old != null && abs(value - old) > HARDEST * seconds.coerceAtLeast(1f)) {
            // A leap no motorcycle makes. A second one to about the same speed means that it is true.
            val before = doubted
            doubted = value
            if (before == null || abs(value - before) > ALIKE) return null
        }
        doubted = null
        believed = value
        at = atMs
        // A parked bike drifts by a kilometre an hour or two, and by more where GPS itself is less sure.
        moving = value >= if (moving) STANDING else maxOf(STANDING, minOf(speedError ?: 0f, STARTING))
        return if (moving) value else 0f
    }

    companion object {
        /** In m/s, nearly 400 km/h. Nothing on the road is faster. */
        private const val FASTEST = 110f
        /** Harder than any bike brakes or accelerates, in m/s². */
        private const val HARDEST = 16f
        private const val ALIKE = 8f
        private const val FORGET_S = 10f
        /** Without a speed from GPS, a ride slower than this cannot be told from standing. */
        private const val HIDDEN = 3.5f
        private const val STANDING = 2.5f / 3.6f
        private const val STARTING = 1.5f
        /** More than 10 km/h off is no speed to show. */
        private const val ROUGH = 3f

        fun usable(speed: Float?, error: Float?) =
            speed != null && speed.isFinite() && speed in 0f..FASTEST && (error == null || error <= ROUGH)
    }
}
