package app.tourdeck.os

import app.tourdeck.os.design.DeckArt
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.lineProgress
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.rgba
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.layers.PropertyFactory.lineGradient

/**
 * The stretch of the route around the rider, in metres from the start. Only this one carries the fade, as a change of
 * colour and not of shape. What lies before and after it is drawn in one colour and stays as it is for a kilometre or more,
 * so a long route costs no more than a short one. The map library has 256 steps of colour for a line: here one is 12 m.
 */
internal data class TrailWindow(val from: Double, val to: Double) {
    /** False when it is time for the next one. That happens where nobody looks: far behind and far ahead. */
    fun fits(passed: Double, metres: Double) =
        (from == 0.0 || passed - from >= FADE_M) && (to >= metres || to - passed >= AHEAD_M)

    /** Where the fade begins and ends, as parts of this stretch. Before the start of the route nothing is faded. */
    fun fade(passed: Double): Pair<Float, Float> {
        val length = (to - from).coerceAtLeast(1.0)
        return ((passed - FADE_M - from) / length).toFloat() to ((passed - from) / length).toFloat()
    }

    companion object {
        const val FADE_M = 35.0
        private const val BEHIND_M = 400.0
        private const val AHEAD_M = 1200.0
        private const val REACH_M = 2600.0

        fun around(passed: Double, metres: Double) =
            TrailWindow((passed - BEHIND_M).coerceAtLeast(0.0), (passed + REACH_M).coerceAtMost(metres))
    }
}

/** Bright ahead, dim behind. The shape goes to the map once for each stretch, each place only moves the fade. */
internal class RouteTrail(private val style: Style, private val route: Route) {
    private var window: TrailWindow? = null
    private var last: Double? = null
    /** Metres that are dim on the map. */
    private var dim = 0.0

    /**
     * [glides]: the arrow needs until the next place to get to this one, so the fade ends where it is now. Otherwise the
     * road before the arrow would be dim.
     */
    fun show(passed: Double, glides: Boolean) {
        val before = last ?: passed
        // More than a second of road is a leap, after a tunnel for example. If the rider then stands, no other place would follow.
        val edge = if (glides && passed - before in 0.0..LAG_M) before else passed
        last = passed
        var now = window
        if (now == null || !now.fits(edge, route.metres)) {
            now = TrailWindow.around(edge, route.metres)
            style.fill(ROUTE_DONE, route.part(0.0, now.from).toShape())
            style.fill(ROUTE_AHEAD, route.part(now.to, route.metres).toShape())
            look(now, edge)
            style.fill(ROUTE, route.part(now.from, now.to).toShape())
            window = now
        } else if (edge != dim) look(now, edge)
        dim = edge
    }

    private fun look(at: TrailWindow, edge: Double) {
        val (begin, end) = at.fade(edge)
        fun between(done: Expression, ahead: Expression) =
            lineGradient(interpolate(linear(), lineProgress(), stop(begin, done), stop(end, ahead)))
        style.getLayer("route")?.setProperties(between(DONE, AHEAD))
        style.getLayer("route-glow")?.setProperties(between(NO_GLOW, GLOW))
    }

    companion object {
        private fun color(hex: String, alpha: Float = 1f): Expression =
            hex.drop(1).chunked(2).map { it.toInt(16) }.let { (r, g, b) -> rgba(r, g, b, alpha) }

        private val DONE = color(DeckArt.ROUTE_DONE)
        private val AHEAD = color(DeckArt.ROUTE)
        private val GLOW = color(DeckArt.ROUTE_GLOW)
        private val NO_GLOW = color(DeckArt.ROUTE_GLOW, 0f)

        /** What a rider covers in a second at 200 km/h. */
        private const val LAG_M = 56.0

        /** No route on the map. */
        fun clear(style: Style) = listOf(ROUTE_DONE, ROUTE_AHEAD, ROUTE).forEach { style.fill(it, null) }
    }
}

private fun List<Point>.toShape() = takeIf { it.size > 1 }?.toLine()
