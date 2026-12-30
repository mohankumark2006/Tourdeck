package app.tourdeck.os

import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

// Distances are kept in metres and temperatures in Celsius. Only what is shown and said has a unit; SpeedUnit is the same
// for speeds.

private const val MILE = 1609.344
private const val FOOT = 0.3048

enum class DistanceUnit(val label: String) {
    Kilometres("km"), Miles("mi");

    companion object { val current get() = DeckSettings.distanceUnit.value }
}

enum class TemperatureUnit(val label: String) {
    Celsius("°C"), Fahrenheit("°F");

    fun of(celsius: Double) = if (this == Celsius) celsius else celsius * 9 / 5 + 32

    companion object { val current get() = DeckSettings.temperatureUnit.value }
}

/** The way ahead, in round numbers. */
fun distanceText(metres: Double, unit: DistanceUnit = DistanceUnit.current): String {
    val small = if (unit == DistanceUnit.Miles) metres / FOOT else metres
    val large = if (unit == DistanceUnit.Miles) metres / MILE else metres / 1000
    return when {
        unit == DistanceUnit.Kilometres && metres < 1000 -> "${(small / 10).roundToInt() * 10} m"
        unit == DistanceUnit.Miles && large < 0.1 -> "${(small / 10).roundToInt() * 10} ft"
        large < 10 -> "%.1f ${unit.label}".format(large)
        else -> "${large.roundToInt()} ${unit.label}"
    }
}

/** Rounded down: a distance that was not ridden yet is not shown. Used by every screen, so all show the same. */
fun rideDistance(metres: Double, unit: DistanceUnit = DistanceUnit.current): String {
    val shown = if (unit == DistanceUnit.Miles) metres / MILE else metres / 1000
    return if (shown < 1000) String.format(Locale.US, "%.1f ${unit.label}", floor(shown * 10) / 10)
    else String.format(Locale.US, "%,d ${unit.label}", shown.toLong())
}

/** Round numbers are easier to hear, and GPS is not more exact than that. */
internal fun spokenDistance(metres: Double, unit: DistanceUnit = DistanceUnit.current): String {
    val miles = unit == DistanceUnit.Miles
    if (miles && metres < MILE * 0.15) return "${(metres / FOOT / 50).roundToInt().coerceAtLeast(1) * 50} feet"
    if (!miles && metres < 975) {
        val step = if (metres < 200) 10 else 50
        return "${(metres / step).roundToInt() * step} metres"
    }
    val tenths = (metres / (if (miles) MILE else 1000.0) * 10).roundToInt()
    val number = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    val name = if (miles) "mile" else "kilometre"
    return if (number == "1") "1 $name" else "$number ${name}s"
}

/** Whole degrees without the letter, for places where the unit is clear. */
fun degrees(celsius: Double, unit: TemperatureUnit = TemperatureUnit.current) = "${unit.of(celsius).roundToInt()}°"

fun temperature(celsius: Double, unit: TemperatureUnit = TemperatureUnit.current) = degrees(celsius, unit) + unit.label.last()
