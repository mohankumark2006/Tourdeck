package app.tourdeck.os

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

data class Point(val lat: Double, val lng: Double) {
    val isReal get() = lat in -90.0..90.0 && lng in -180.0..180.0
}

data class Place(val name: String, val detail: String, val point: Point, val kind: String = "")

/** One instruction. [at] is its distance from the start of the route, in metres. */
data class Turn(
    val text: String, val modifier: String, val arrive: Boolean, val at: Double, val kind: TurnKind = TurnKind.Turn
)

enum class TurnKind { Turn, UTurn, Roundabout }

/** For a turn the provider does not describe. Nothing is guessed from the shape of the line. */
internal const val NO_WORDS = "Follow the marked line"

class Route(
    val points: List<Point>,
    val turns: List<Turn>,
    private val legStarts: DoubleArray,
    private val legSeconds: DoubleArray,
    /** The main roads, to tell two routes apart. */
    val via: String = "",
    /** From the end of the route to the place itself. A road does not lead everywhere. */
    val short: Double = 0.0,
    /** Who worked it out, and for what. */
    val provider: String = "",
    val profile: TravelProfile = TravelProfile.Car,
    val facts: RouteFacts = RouteFacts()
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

    /** [heading] is where the road leads at that place, in degrees from north. */
    class Match(val along: Double, val offBy: Double, val heading: Double = 0.0)

    /**
     * Finds where [here] is on the route, preferring the stretch just ahead of [from]. Where the route uses a road in
     * both directions, [heading] tells which of the two it is.
     */
    fun match(here: Point, from: Double, heading: Float? = null): Match {
        if (heading != null) nearest(here, from - 100, from + 1500, heading)?.takeIf { it.offBy <= OFF_ROUTE }?.let { return it }
        val near = nearest(here, from - 100, from + 1500)
        return if (near != null && near.offBy <= OFF_ROUTE) near
        else nearest(here, 0.0, metres) ?: Match(from, Double.MAX_VALUE)
    }

    private fun nearest(here: Point, low: Double, high: Double, heading: Float? = null): Match? {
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
            val leads = Math.toDegrees(atan2(dx, dy)).mod(360.0)
            if (heading != null && (length == 0.0 || OffRoute.apart(leads, heading.toDouble()) > 90)) continue
            val t = if (length == 0.0) 0.0 else (-(ax * dx + ay * dy) / length).coerceIn(0.0, 1.0)
            val off = hypot(ax + t * dx, ay + t * dy)
            if (best == null || off < best.offBy) best = Match(
                along[i - 1] + t * (along[i] - along[i - 1]), off, leads
            )
        }
        return best
    }

    /** The line between two distances from the start. Empty when nothing is between them. */
    fun part(from: Double, to: Double): List<Point> {
        val low = from.coerceIn(0.0, metres)
        val high = to.coerceIn(0.0, metres)
        if (high <= low) return emptyList()
        return buildList {
            add(at(low))
            for (i in points.indices) if (along[i] > low && along[i] < high) add(points[i])
            add(at(high))
        }
    }

    private fun at(metres: Double): Point {
        val i = along.indexOfFirst { it >= metres }.coerceAtLeast(1)
        val length = along[i] - along[i - 1]
        val t = if (length == 0.0) 0.0 else (metres - along[i - 1]) / length
        val (a, b) = points[i - 1] to points[i]
        return Point(a.lat + t * (b.lat - a.lat), a.lng + t * (b.lng - a.lng))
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
        /** Metres. Closer than this to the line counts as on it when looking for the place. */
        const val OFF_ROUTE = 50.0

        fun distance(a: Point, b: Point) = hypot(
            (a.lng - b.lng) * 111_320 * cos(Math.toRadians((a.lat + b.lat) / 2)), (a.lat - b.lat) * 111_320
        )
    }
}

fun durationText(seconds: Double): String {
    val minutes = (seconds / 60).roundToInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}
