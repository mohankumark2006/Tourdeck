package app.tourdeck.os

import kotlin.math.roundToInt

/**
 * The weather of one hour, or of [hours] hours further ahead, where services know less. What a service does not say is
 * null and stays unknown on the screen. Speeds are in m/s, like everywhere in the app; [from] is in degrees.
 */
data class WeatherHour(
    val at: Long, val hours: Int, val celsius: Double, val sky: Weather.Sky?, val words: String,
    val feels: Double? = null, val humidity: Int? = null, val wind: Float? = null, val from: Int? = null,
    /** Rain and snow during this time in mm. A forecast, not a measurement. */
    val rainMm: Double? = null,
    /** How likely rain is, in percent. Not every service says so for every country. Never worked out from [rainMm]. */
    val rainChance: Int? = null, val thunder: Boolean = false
) {
    val end get() = at + hours * HOUR_MS
    /** Worth a warning. A tenth of a millimetre does not even wet the road. */
    val rains get() = (rainMm ?: 0.0) >= Rain.WET_MM * hours || thunder

    companion object { const val HOUR_MS = 3_600_000L }
}

/** Who made a forecast. The licence of the data asks for it. */
data class WeatherCredit(val name: String, val licence: String, val link: String)

/** Why there is no new weather, in words for the screen. */
enum class WeatherProblem(val title: String, val detail: String) {
    NotAllowed("Location not allowed", "Allow location, exact or approximate, to see the weather where you are."),
    LocationOff("Location is off", "Turn on location to see the weather where you are."),
    NoPlace("Waiting for location", "The weather appears as soon as the phone knows where it is."),
    NoInternet("No internet", "The weather comes back with the connection."),
    Timeout("Weather is slow", "The weather service took too long. TOUR DECK tries again by itself."),
    Down("Weather unavailable", "The weather service does not answer now. TOUR DECK tries again by itself."),
    TooMany("Weather is busy", "The weather service asks for a pause. TOUR DECK tries again later."),
    BadAnswer("Weather unavailable", "The weather service sent no usable answer. TOUR DECK tries again by itself.")
}

/** What the weather card and page can show. They never make up a value. */
sealed interface Weather {
    enum class Sky { Clear, PartlyCloudy, Cloudy, Rain, Storm, Snow, Fog }

    data object Loading : Weather
    data class Unavailable(val problem: WeatherProblem) : Weather

    /**
     * [now] is the running hour, [next] what comes after it. [live] is false for a kept answer that could not be
     * renewed; [problem] says why. [place] is null where no town is near.
     */
    data class Report(
        val now: WeatherHour, val next: List<WeatherHour>, val place: String?, val updatedAt: Long, val live: Boolean,
        val credit: WeatherCredit, val problem: WeatherProblem? = null
    ) : Weather
}

/** What the screens read. */
interface WeatherSource {
    val now: Weather
    /** A question is on its way. */
    val busy: Boolean
    /** The rider wants news. Does nothing while the service would only repeat itself. */
    fun refresh()
}

/** Rain on the way, only from what the service says. It tells about the sky, never about the road. */
data class Rain(val at: Long, val now: Boolean, val what: String) {
    companion object {
        const val WET_MM = 0.2
        /** From here on weather services speak of heavy rain. */
        const val HEAVY_MM = 7.6
        private const val AHEAD_MS = 6 * WeatherHour.HOUR_MS

        /** The first wet hour of the next six, or null. */
        fun ahead(report: Weather.Report): Rain? {
            val near = (listOf(report.now) + report.next).filter { it.at < report.now.at + AHEAD_MS }
            val first = near.firstOrNull { it.rains } ?: return null
            return Rain(first.at, first == report.now, when {
                first.thunder -> "Thunderstorm"
                first.sky == Weather.Sky.Snow -> "Snow or sleet"
                (first.rainMm ?: 0.0) >= HEAVY_MM * first.hours -> "Heavy rain"
                else -> "Rain"
            })
        }
    }
}

// ---- Words and numbers for the screens ----

fun degrees(celsius: Double) = "${celsius.roundToInt()}°"

/** Tells a chance from an amount: "Rain 40%", or "0.4 mm", or "No rain". Null when the service says neither. */
fun rainText(hour: WeatherHour): String? = when {
    hour.rainChance != null -> "Rain ${hour.rainChance}%"
    else -> hour.rainMm?.let(::amountText)
}

fun amountText(mm: Double) = when {
    mm < 0.05 -> "No rain"
    mm < 10 -> "%.1f mm".format(mm)
    else -> "${mm.roundToInt()} mm"
}

/** "12 km/h NE": where it comes from, as weather reports say it. */
fun windText(hour: WeatherHour, unit: SpeedUnit = SpeedUnit.current): String? =
    hour.wind?.let { "${unit.of(it)} ${unit.label}" + hour.from?.let { from -> " " + compass(from) }.orEmpty() }

fun compass(degrees: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(degrees.mod(360) / 45.0).roundToInt() % 8]
