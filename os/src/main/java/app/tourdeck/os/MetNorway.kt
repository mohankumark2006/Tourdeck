package app.tourdeck.os

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Locationforecast 2.0 of the Norwegian Meteorological Institute: the whole world, no key, also for apps that earn money.
 * Its rules are in TOUR_DECK_WEATHER.md. How likely rain is, it only says for the north of Europe.
 */
internal object MetNorway : WeatherProvider {
    override val credit = WeatherCredit("MET Norway", "CC BY 4.0", "api.met.no")

    /** Tests put their own answers here. */
    internal var fetch: suspend (String, Map<String, String>) -> Http.Answer = Http::get

    private const val RATE_PAUSE_MS = 30 * 60_000L

    override suspend fun ask(at: Point, since: String?): WeatherProvider.Answer {
        val url = "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=%.2f&lon=%.2f".format(Locale.US, at.lat, at.lng)
        val headers = buildMap {
            if (BuildConfig.CONTACT.isNotEmpty()) put("User-Agent", "${Http.APP} ${BuildConfig.CONTACT}")
            if (since != null) put("If-Modified-Since", since)
        }
        val answer = try {
            fetch(url, headers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw WeatherException(WeatherProblem.Timeout, cause = e)
        } catch (e: IOException) {
            throw WeatherException(WeatherProblem.NoInternet, cause = e)
        }
        // No place in here.
        Log.d("TourdeckWeather", "${credit.name}: ${answer.code}, ${answer.body.length} characters")
        val goodUntil = answer.header("Expires")?.let(::date)
        return when (answer.code) {
            // 203 is an answer too, with the warning that this version will end.
            200, 203 -> WeatherProvider.Answer.New(withContext(Dispatchers.Default) { read(answer.body) }, answer.header("Last-Modified"), goodUntil)
            304 -> WeatherProvider.Answer.Same(goodUntil)
            429 -> {
                val asked = answer.header("Retry-After")?.trim()?.toLongOrNull()?.times(1000) ?: 0
                throw WeatherException(WeatherProblem.TooMany, asked.coerceIn(RATE_PAUSE_MS, 24 * RATE_PAUSE_MS))
            }
            // The service does not want this app. Asking again soon would make it worse.
            403 -> throw WeatherException(WeatherProblem.Down, 2 * RATE_PAUSE_MS)
            else -> throw WeatherException(WeatherProblem.Down)
        }
    }

    private fun date(text: String) = try {
        ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    } catch (e: DateTimeParseException) {
        null
    }

    internal fun read(body: String): Forecast {
        val list = try {
            JSONObject(body).getJSONObject("properties").getJSONArray("timeseries")
        } catch (e: JSONException) {
            throw WeatherException(WeatherProblem.BadAnswer, cause = e)
        }
        val hours = (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::hour) }.sortedBy { it.at }
        if (hours.isEmpty()) throw WeatherException(WeatherProblem.BadAnswer)
        return Forecast(hours)
    }

    /** Null without a time, a temperature, or anything about the hours after it. */
    private fun hour(item: JSONObject): WeatherHour? {
        val at = try { Instant.parse(item.optString("time")).toEpochMilli() } catch (e: DateTimeParseException) { return null }
        val data = item.optJSONObject("data") ?: return null
        val facts = data.optJSONObject("instant")?.optJSONObject("details") ?: return null
        val length = if (data.has("next_1_hours")) 1 else 6
        val after = data.optJSONObject("next_${length}_hours") ?: return null
        val sums = after.optJSONObject("details")
        val code = after.optJSONObject("summary")?.optString("symbol_code").orEmpty().substringBefore('_')
        val sky = sky(code)
        return WeatherHour(
            at, length, facts.number("air_temperature", -90.0..65.0) ?: return null, sky,
            // A code nobody has told us about yet stays without words.
            if (sky == null) "" else words(code), facts.number("apparent_air_temperature", -120.0..90.0),
            facts.number("relative_humidity", 0.0..101.0)?.roundToInt()?.coerceAtMost(100),
            facts.number("wind_speed", 0.0..120.0)?.toFloat(), facts.number("wind_from_direction", 0.0..360.0)?.toInt(),
            sums?.number("precipitation_amount", 0.0..1000.0),
            sums?.number("probability_of_precipitation", 0.0..100.0)?.let { it.roundToInt() }, "thunder" in code
        )
    }

    /** Null for what is missing, is no number, or cannot be. */
    private fun JSONObject.number(name: String, possible: ClosedFloatingPointRange<Double>) =
        optDouble(name).takeIf { it in possible }

    private fun sky(code: String): Weather.Sky? = when {
        "thunder" in code -> Weather.Sky.Storm
        "snow" in code || "sleet" in code -> Weather.Sky.Snow
        "rain" in code -> Weather.Sky.Rain
        code == "clearsky" -> Weather.Sky.Clear
        code == "fair" || code == "partlycloudy" -> Weather.Sky.PartlyCloudy
        code == "cloudy" -> Weather.Sky.Cloudy
        code == "fog" -> Weather.Sky.Fog
        else -> null
    }

    /** "heavyrainshowersandthunder" becomes "Heavy rain showers, thunder". The service misspells some of them. */
    private fun words(code: String): String {
        val thunder = "thunder" in code
        val base = code.removeSuffix("andthunder")
        val strength = listOf("light", "heavy").firstOrNull(base::startsWith).orEmpty()
        val showers = base.endsWith("showers")
        val kind = when (base) {
            "clearsky" -> "clear sky"
            "partlycloudy" -> "partly cloudy"
            else -> listOf("sleet", "snow", "rain").firstOrNull { it in base } ?: base
        }
        return (listOf(strength, kind, if (showers) "showers" else "").filter { it.isNotEmpty() }.joinToString(" ") +
            if (thunder) ", thunder" else "").replaceFirstChar(Char::uppercase)
    }
}
