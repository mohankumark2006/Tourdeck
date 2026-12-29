package app.tourdeck.os

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

data class Point(val lat: Double, val lng: Double) {
    val isReal get() = lat in -90.0..90.0 && lng in -180.0..180.0
}

data class Place(val name: String, val detail: String, val point: Point, val kind: String = "")

/** One instruction. [at] is its distance from the start of the route, in metres. */
data class Turn(val text: String, val modifier: String, val arrive: Boolean, val at: Double)

class Route(
    val points: List<Point>,
    val turns: List<Turn>,
    private val legStarts: DoubleArray,
    private val legSeconds: DoubleArray,
    /** The main roads, to tell two routes apart. */
    val via: String = "",
    /** From the end of the route to the place itself. A road does not lead everywhere. */
    val short: Double = 0.0
) {
    /** Distance from the start to each point. */
    private val along = DoubleArray(points.size)
    val metres get() = along.last()
    val seconds get() = legSeconds.sum()
    /** The place is a walk away from the last road. */
    val endsShort get() = short > 200

    init {
        for (i in 1 until points.size) along[i] = along[i - 1] + distance(points[i - 1], points[i])
    }

    class Match(val along: Double, val offBy: Double)

    /** Finds where [here] is on the route, preferring the stretch just ahead of [from]. */
    fun match(here: Point, from: Double): Match {
        val near = nearest(here, from - 100, from + 1500)
        return if (near != null && near.offBy <= OFF_ROUTE) near
        else nearest(here, 0.0, metres) ?: Match(from, Double.MAX_VALUE)
    }

    private fun nearest(here: Point, low: Double, high: Double): Match? {
        var best: Match? = null
        val kx = 111_320 * cos(Math.toRadians(here.lat))
        for (i in 1 until points.size) {
            if (along[i] < low) continue
            if (along[i - 1] > high) break
            val ax = (points[i - 1].lng - here.lng) * kx
            val ay = (points[i - 1].lat - here.lat) * 111_320
            val dx = (points[i].lng - here.lng) * kx - ax
            val dy = (points[i].lat - here.lat) * 111_320 - ay
            val length = dx * dx + dy * dy
            val t = if (length == 0.0) 0.0 else (-(ax * dx + ay * dy) / length).coerceIn(0.0, 1.0)
            val off = hypot(ax + t * dx, ay + t * dy)
            if (best == null || off < best.offBy) best = Match(along[i - 1] + t * (along[i] - along[i - 1]), off)
        }
        return best
    }

    fun secondsLeft(from: Double): Double {
        var left = 0.0
        for (i in legStarts.indices) {
            val end = if (i + 1 < legStarts.size) legStarts[i + 1] else metres
            val length = end - legStarts[i]
            if (end <= from || length <= 0) continue
            left += legSeconds[i] * ((end - maxOf(from, legStarts[i])) / length)
        }
        return left
    }

    companion object {
        const val OFF_ROUTE = 50.0

        fun distance(a: Point, b: Point) = hypot(
            (a.lng - b.lng) * 111_320 * cos(Math.toRadians((a.lat + b.lat) / 2)), (a.lat - b.lat) * 111_320
        )
    }
}

fun distanceText(metres: Double) = when {
    metres < 1000 -> "${(metres / 10).roundToInt() * 10} m"
    metres < 10_000 -> "%.1f km".format(metres / 1000)
    else -> "${(metres / 1000).roundToInt()} km"
}

fun durationText(seconds: Double): String {
    val minutes = (seconds / 60).roundToInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}
