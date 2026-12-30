package app.tourdeck.os

import java.time.Instant

/** Made-up answers in the format of the service. No number in here was ever measured. */
internal object WeatherSamples {
    const val HOUR = 3_600_000L
    val NOON = Instant.parse("2026-12-30T12:00:00Z").toEpochMilli()
    val HERE = Point(12.97, 77.59)
    val CREDIT = WeatherCredit("Test Weather", "Test licence", "example.org")

    fun entry(
        hour: Int, celsius: Any? = 24.4, symbol: String? = "partlycloudy_day", mm: Any? = 0.0, chance: Any? = null,
        more: String = ""","relative_humidity":61.6,"wind_speed":3.4,"wind_from_direction":85.1,"apparent_air_temperature":25.6""",
        length: Int = 1
    ): String {
        val rain = listOfNotNull(mm?.let { """"precipitation_amount":$it""" }, chance?.let { """"probability_of_precipitation":$it""" })
        val facts = if (celsius == null) more.removePrefix(",") else """"air_temperature":$celsius$more"""
        return """{"time":"${Instant.ofEpochMilli(NOON + hour * HOUR)}","data":{"instant":{"details":{$facts}},
            "next_${length}_hours":{"summary":{${symbol?.let { """"symbol_code":"$it"""" }.orEmpty()}},"details":{${rain.joinToString(",")}}}}}"""
    }

    fun answer(vararg entries: String) = """{"properties":{"meta":{},"timeseries":[${entries.joinToString(",")}]}}"""

    fun hour(
        at: Int, celsius: Double = 24.4, sky: Weather.Sky? = Weather.Sky.PartlyCloudy, words: String = "Partly cloudy", mm: Double? = 0.0,
        chance: Int? = null, wind: Float? = 3.4f, hours: Int = 1, thunder: Boolean = false
    ) = WeatherHour(NOON + at * HOUR, hours, celsius, sky, words, celsius + 1, 62, wind, 85, mm, chance, thunder)

    fun report(
        now: WeatherHour = hour(0), next: List<WeatherHour> = (1..30).map { hour(it, 20.0 + it % 9) }, place: String? = "Bengaluru",
        live: Boolean = true, problem: WeatherProblem? = null
    ) = Weather.Report(now, next, place, NOON, live, CREDIT, problem)
}
