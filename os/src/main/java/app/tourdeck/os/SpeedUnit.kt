package app.tourdeck.os

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * The only place where a speed gets a unit. Everything else passes metres per second around, as GPS gives them.
 * [dial] is where the gauge ends: 100 mph is 161 km/h, so its hand hardly moves when the unit changes.
 */
enum class SpeedUnit(val label: String, val spoken: String, private val perMetre: Float, val dial: Int) {
    Kmh("km/h", "kilometres per hour", 3.6f, 160),
    Mph("mph", "miles per hour", 3.6f / 1.609344f, 100);

    /** The whole number to show for [speed] in m/s. */
    fun of(speed: Float) = (speed * perMetre).roundToInt()

    /** Back to m/s. */
    fun speed(shown: Int) = shown / perMetre

    companion object {
        /** What the rider chose. */
        var current by mutableStateOf(Kmh)
            private set

        fun load(context: Context) {
            val saved = prefs(context).getString("speedUnit", null)
            current = entries.firstOrNull { it.name == saved } ?: Kmh
        }

        fun choose(context: Context, unit: SpeedUnit) {
            prefs(context).edit().putString("speedUnit", unit.name).apply()
            current = unit
        }

        private fun prefs(context: Context) = context.getSharedPreferences("tourdeck", Context.MODE_PRIVATE)
    }
}
