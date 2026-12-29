package app.tourdeck.os

import kotlin.math.abs
import kotlin.math.roundToInt

/** Says each turn once well ahead and once just before it, earlier at higher speed. Only words of the provider. */
internal class Announcer(private val say: (String) -> Unit) {
    /** A turn is known by its words and its distance to the destination: a new route brings the same turn again. */
    private class Said(val text: String, val toEnd: Double, val at: Long, var now: Boolean)

    private val said = mutableListOf<Said>()

    fun reset() = said.clear()

    /** What was said long ago may be said again on a new route: the rider can come to the same turn a second time. */
    fun newRoute(now: Long) { said.removeAll { now - it.at > REPEAT_MS } }

    fun update(route: Route, turn: Turn, toNext: Double, speed: Float, now: Long) {
        val close = maxOf(40f, speed * 5)
        val early = maxOf(250f, speed * 30)
        if (toNext > early) return
        val toEnd = route.metres - turn.at
        val before = said.firstOrNull { it.text == turn.text && abs(it.toEnd - toEnd) < SAME_M }
        if (toNext <= close) {
            if (before?.now == true) return
            if (before == null) said += Said(turn.text, toEnd, now, true) else before.now = true
            if (turn.arrive) return
            // No time for a call of its own when the next one follows at once.
            val then = route.turns.firstOrNull { it.at > turn.at && it.at - turn.at <= maxOf(80f, speed * 6) && !it.arrive }
            say(turn.text + then?.let { ", then ${it.text.replaceFirstChar(Char::lowercase)}" }.orEmpty())
        } else if (before == null) {
            said += Said(turn.text, toEnd, now, false)
            // Skip the early call when the turn itself comes only moments later.
            if (toNext > close * 1.5) say("In ${spoken(toNext)}, ${turn.text.replaceFirstChar(Char::lowercase)}")
        }
    }

    companion object {
        private const val REPEAT_MS = 60_000L
        private const val SAME_M = 40.0

        /** Round numbers are easier to hear, and GPS is not more exact than that. */
        internal fun spoken(metres: Double): String {
            if (metres < 975) {
                val step = if (metres < 200) 10 else 50
                return "${(metres / step).roundToInt() * step} metres"
            }
            val tenths = (metres / 100).roundToInt()
            val number = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
            return if (number == "1") "1 kilometre" else "$number kilometres"
        }
    }
}
