package app.tourdeck.os

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns GPS speeds into the number on the dial. GPS already smooths its speed, so this adds no delay: it only
 * drops impossible values, and holds back a sudden leap until the next fix agrees with it.
 */
internal class SpeedFilter {
    private var shown = 0f
    private var at = 0L
    private var doubted = false

    /** [speed] in m/s, or null when the fix has none. Returns whole km/h, or null for "leave the old one". */
    fun next(speed: Float?, movedMetres: Float, error: Float, atMs: Long): Int? {
        val seconds = (atMs - at) / 1000f
        val first = at == 0L || seconds > FORGET_S
        val value = when {
            speed != null && speed.isFinite() && speed in 0f..FASTEST -> speed
            // No usable speed: distance over time, but only where the move is bigger than the GPS error.
            !first && seconds > 0 && movedMetres > error -> (movedMetres / seconds).takeIf { it <= FASTEST } ?: return null
            speed == null -> 0f
            else -> return null
        }
        if (!first && !doubted && abs(value - shown) > HARDEST * seconds.coerceAtLeast(1f)) {
            doubted = true
            return null
        }
        doubted = false
        shown = value
        at = atMs
        // A parked bike drifts by a kilometre an hour or two.
        return (value * 3.6f).roundToInt().let { if (it <= STANDING_KMH) 0 else it }
    }

    private companion object {
        const val FASTEST = 110f
        /** Harder than any bike brakes or accelerates, in m/s². */
        const val HARDEST = 16f
        const val FORGET_S = 5f
        const val STANDING_KMH = 2
    }
}
