package app.tourdeck.os

import kotlin.math.abs

/** Every number behind "the rider has left the route". Described in TOUR_DECK_ROUTE_GUIDANCE.md. */
internal data class OffRouteRules(
    /** Metres beside the line that are still on it. The error GPS admits is added. */
    val margin: Double = Route.OFF_ROUTE,
    /** Fixes in a row beside the line before it counts. */
    val fixes: Int = 3,
    /** Metres the rider must really have moved since the first of them. GPS wanders while a motorcycle stands. */
    val moved: Double = 25.0,
    /** Moving the same way as the road, less than twice the allowed distance away: a service road, or a GPS that errs. */
    val fixesAlongside: Int = 10,
    val sameWay: Double = 30.0,
    /** On the line, but riding back: this many degrees apart, for this many metres. */
    val wrongWay: Double = 135.0,
    val wrongWayMetres: Double = 150.0,
    /** Longer without a fix, and counting starts again. */
    val gapMs: Long = 10_000
)

/** Decides from several fixes, never from one, if the rider is off the route. Knows no server and no screen. */
internal class OffRoute(private val rules: OffRouteRules = OffRouteRules()) {
    enum class State { On, Unsure, Off }

    private var count = 0
    private var first: Point? = null
    private var turnedAt: Double? = null
    private var lastAt = 0L
    private var off = false

    fun reset() {
        count = 0
        first = null
        turnedAt = null
        off = false
    }

    /** [heading] only when the rider moves fast enough for it to mean something. */
    fun next(here: Point, match: Route.Match, accuracy: Float, heading: Float?, now: Long): State {
        if (now - lastAt > rules.gapMs) reset()
        lastAt = now
        val limit = rules.margin + accuracy
        val apart = heading?.let { apart(it.toDouble(), match.heading) }
        if (match.offBy <= limit) {
            count = 0
            first = null
            if (apart == null) return if (turnedAt == null) on() else if (off) State.Off else State.Unsure
            if (apart < rules.wrongWay) {
                turnedAt = null
                return on()
            }
            val from = turnedAt ?: match.along.also { turnedAt = it }
            // Ahead again without having turned: the line passes here twice.
            if (match.along > from) turnedAt = match.along
            if (from - match.along >= rules.wrongWayMetres) off = true
            return if (off) State.Off else State.Unsure
        }
        turnedAt = null
        if (off) return State.Off
        count++
        val start = first ?: here.also { first = it }
        val alongside = apart != null && apart <= rules.sameWay && match.offBy <= 2 * limit
        off = count >= (if (alongside) rules.fixesAlongside else rules.fixes) && Route.distance(start, here) >= rules.moved
        return if (off) State.Off else State.Unsure
    }

    private fun on(): State {
        off = false
        return State.On
    }

    companion object {
        /** Degrees between two directions, 0 to 180. */
        fun apart(a: Double, b: Double) = abs((a - b + 540).mod(360.0) - 180)
    }
}
