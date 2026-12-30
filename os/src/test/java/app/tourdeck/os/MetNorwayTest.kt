package app.tourdeck.os

import app.tourdeck.os.WeatherSamples.HERE
import app.tourdeck.os.WeatherSamples.NOON
import app.tourdeck.os.WeatherSamples.answer
import app.tourdeck.os.WeatherSamples.entry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Made-up answers. Nothing here uses the internet; the real service is checked by hand, see TOUR_DECK_WEATHER.md. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class MetNorwayTest {
    private var url = ""
    private var sent = emptyMap<String, String>()

    @After fun end() { MetNorway.fetch = Http::get }

    private fun server(code: Int, body: String = "", vararg headers: Pair<String, String>) {
        MetNorway.fetch = { to, with -> url = to; sent = with; Http.Answer(code, body, headers.toMap().mapKeys { it.key.lowercase() }) }
    }

    private fun ask(since: String? = null) = runBlocking { MetNorway.ask(HERE, since) }
    private fun fails() = try { ask(); fail("answered"); throw AssertionError() } catch (e: WeatherException) { e }
    private fun breaks(with: IOException): WeatherException { MetNorway.fetch = { _, _ -> throw with }; return fails() }

    @Test fun aGoodAnswerIsReadCompletely() {
        server(
            200, answer(entry(0, 24.4, "lightrain", 0.6, 45.4), entry(1, length = 6)),
            "Expires" to "Wed, 30 Dec 2026 12:31:32 GMT", "Last-Modified" to "Wed, 30 Dec 2026 12:01:00 GMT"
        )
        val new = ask() as WeatherProvider.Answer.New
        val hour = new.forecast.hours.first()
        assertEquals(WeatherHour(NOON, 1, 24.4, Weather.Sky.Rain, "Light rain", 25.6, 62, 3.4f, 85, 0.6, 45), hour)
        assertEquals(6, new.forecast.hours[1].hours)
        assertEquals(NOON + (31 * 60 + 32) * 1000, new.goodUntil)
        assertEquals("Wed, 30 Dec 2026 12:01:00 GMT", new.stamp)
    }

    @Test fun theQuestionSaysNoMoreThanItMust() {
        server(304)
        assertTrue(ask("a stamp") is WeatherProvider.Answer.Same)
        assertEquals("https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=12.97&lon=77.59", url)
        assertEquals("a stamp", sent["If-Modified-Since"])
    }

    @Test fun missingFactsStayUnknown() {
        val hour = MetNorway.read(answer(entry(0, 24, null, null, null, ""))).hours.single()
        assertEquals(24.0, hour.celsius, 0.0)
        listOf(hour.sky, hour.feels, hour.humidity, hour.wind, hour.from, hour.rainMm, hour.rainChance).forEach(::assertNull)
        assertNull(rainText(hour))
        assertNull(windText(hour))
        assertFalse(hour.rains)
    }

    @Test fun impossibleValuesAreNotShown() {
        val more = ""","relative_humidity":900,"wind_speed":-4,"wind_from_direction":"x""""
        val hour = MetNorway.read(answer(entry(0, 24, "raincats", -1, 140, more), entry(1, 900), entry(2, null), "{}", "7")).hours.single()
        listOf(hour.sky, hour.humidity, hour.wind, hour.from, hour.rainMm, hour.rainChance).drop(1).forEach(::assertNull)
    }

    @Test fun nonsenseIsNoWeather() {
        for (body in listOf("", "<html>", "[]", "{}", """{"properties":{}}""", answer(), answer(entry(0, null)))) {
            server(200, body)
            assertEquals(body, WeatherProblem.BadAnswer, fails().problem)
        }
    }

    @Test fun everyFailureHasItsName() {
        assertEquals(WeatherProblem.Timeout, breaks(SocketTimeoutException()).problem)
        assertEquals(WeatherProblem.NoInternet, breaks(UnknownHostException()).problem)
        for (code in listOf(404, 500, 503)) { server(code); assertEquals(WeatherProblem.Down, fails().problem) }
        server(403)
        assertTrue("a refusal needs a pause", fails().pauseMs >= 3_600_000)
    }

    @Test fun tooManyQuestionsMeanAPause() {
        server(429)
        assertEquals(WeatherProblem.TooMany, fails().problem)
        assertEquals(30 * 60_000L, fails().pauseMs)
        server(429, "", "Retry-After" to "7200")
        assertEquals(7_200_000L, fails().pauseMs)
    }

    @Test fun codesBecomeWords() {
        fun read(code: String) = MetNorway.read(answer(entry(0, symbol = code))).hours.single().let { it.sky to it.words }
        assertEquals(Weather.Sky.Clear to "Clear sky", read("clearsky_night"))
        assertEquals(Weather.Sky.PartlyCloudy to "Fair", read("fair_day"))
        assertEquals(Weather.Sky.Rain to "Heavy rain showers", read("heavyrainshowers_day"))
        assertEquals(Weather.Sky.Storm to "Rain, thunder", read("rainandthunder"))
        // The service really spells it like this.
        assertEquals(Weather.Sky.Storm to "Light snow showers, thunder", read("lightssnowshowersandthunder_day"))
        assertEquals(Weather.Sky.Snow to "Sleet", read("sleet"))
        assertEquals(Weather.Sky.Fog to "Fog", read("fog"))
    }
}
