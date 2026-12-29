package app.tourdeck.os

/** What the weather card can show. The card never makes up a value. */
sealed interface Weather {
    enum class Sky { Clear, PartlyCloudy, Cloudy, Rain, Storm, Snow, Fog }

    data object Loading : Weather
    data class Unavailable(val reason: String) : Weather
    data class Now(val celsius: Int, val sky: Sky, val description: String, val place: String) : Weather
}

/** The future weather module implements this with Compose state and sets it as [TourDeckOs.weather]. */
interface WeatherSource {
    val now: Weather
}
