package app.tourdeck.os

import android.content.Context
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
        val current get() = DeckSettings.speedUnit.value

        fun load(context: Context) = DeckSettings.speedUnit.load(context)

        fun choose(context: Context, unit: SpeedUnit) = DeckSettings.speedUnit.choose(context, unit)
    }
}
