package app.tourdeck.os

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tourdeck.os.WeatherSamples.NOON
import app.tourdeck.os.WeatherSamples.hour
import app.tourdeck.os.WeatherSamples.report
import app.tourdeck.os.design.DeckTheme
import org.junit.Assert.*
import org.junit.Test

class WeatherScreensTest : DrawTest() {
    private fun card(name: String, weather: Weather, width: Int = 560) =
        show(name, width, 180) { WeatherCard(weather, Modifier.fillMaxSize()) {} }

    private fun Shown.says(text: String) = assertTrue("$text in ${texts().map { it.first }}", texts().any { text in it.first })
    private fun Shown.silent(text: String) = assertFalse(text, texts().any { text in it.first })

    @Test fun theCardShowsOnlyWhatItKnows() {
        val loading = card("weather-loading", Weather.Loading)
        loading.says("Loading weather")
        assertEquals("no sun while loading", 0, count(loading.picture, yellow))
        WeatherProblem.entries.forEach {
            val off = card("weather-${it.name}", Weather.Unavailable(it))
            off.says(it.title)
            off.says("--°C")
            assertEquals("no sun without weather", 0, count(off.picture, yellow))
        }
        assertTrue("sun", count(card("weather-now", report()).picture, yellow) > 50)
        Weather.Sky.entries.forEach { card("sky-$it", report(hour(0, -3.0, it, "$it"), place = "Leh")) }
        card("sky-unknown", report(hour(0, 20.0, null, "")))
    }

    @Test fun temperatureWindAndPlaceAreOnTheCard() {
        val shown = card("weather-card", report())
        listOf("24°C", "Partly cloudy", "Bengaluru", "12 km/h E", "No rain", "Live ").forEach { shown.says(it) }
        assertEquals("rounded, also below zero", "-3°", degrees(-2.6))
        assertEquals("0°", degrees(-0.4))
    }

    @Test fun windHasTheUnitAndTheDirection() {
        val hour = hour(0, wind = 10f)
        assertEquals("36 km/h E", windText(hour, SpeedUnit.Kmh))
        assertEquals("22 mph E", windText(hour, SpeedUnit.Mph))
        assertEquals("36 km/h", windText(hour.copy(from = null), SpeedUnit.Kmh))
        assertEquals(listOf("N", "N", "NE", "S", "NW", "N"), listOf(0, 22, 23, 180, 337, 338).map(::compass))
    }

    @Test fun chanceAndAmountOfRainAreTwoThings() {
        assertEquals("Rain 70%", rainText(hour(0, mm = 1.2, chance = 70)))
        assertEquals("1.2 mm", rainText(hour(0, mm = 1.2)))
        assertEquals("No rain", rainText(hour(0, mm = 0.0)))
        assertEquals("Rain 0%", rainText(hour(0, mm = 0.0, chance = 0)))
        card("weather-chance", report(hour(0, mm = 1.2, chance = 70))).says("Rain 70%")
        val none = card("weather-no-chance", report(hour(0, mm = null)))
        none.says("Not known")
        none.silent("%")
    }

    @Test fun aKeptForecastSaysSoAndSinceWhen() {
        val live = card("weather-live", report())
        live.silent("Cached")
        val kept = card("weather-cached", report(live = false, problem = WeatherProblem.NoInternet))
        kept.says("Cached ")
        kept.silent("Live")
        page("weather-page-cached", report(live = false, problem = WeatherProblem.NoInternet)).says("Cached, from")
    }

    @Test fun rainAheadIsAWarning() {
        assertNull(Rain.ahead(report()))
        fun ahead(at: Int, mm: Double, hours: Int = 1, thunder: Boolean = false) =
            Rain.ahead(report(next = (1..9).map { if (it == at) hour(it, mm = mm, hours = hours, thunder = thunder) else hour(it) }))
        assertEquals(Rain(NOON + 3 * WeatherSamples.HOUR, false, "Rain"), ahead(3, 0.4))
        assertEquals("Heavy rain", ahead(3, 9.0)?.what)
        assertEquals("nine in six hours is not heavy", "Rain", ahead(3, 9.0, 6)?.what)
        assertEquals("Thunderstorm", ahead(3, 0.0, thunder = true)?.what)
        assertNull("too little", ahead(3, 0.1))
        assertNull("too far away", ahead(7, 5.0))
        assertTrue(Rain.ahead(report(hour(0, mm = 2.0)))!!.now)
        card("weather-rain", report(hour(0, 21.0, Weather.Sky.Rain, "Heavy rain showers, thunder", 12.4))).says("Heavy rain forecast")
    }

    @Test fun theCardFollowsEveryChange() {
        var weather by mutableStateOf<Weather>(Weather.Loading)
        val shown = show("weather-changes", 560, 180) { WeatherCard(weather, Modifier.fillMaxSize()) {} }
        shown.says("Loading weather")
        weather = report(); shown.settle()
        shown.says("24°C")
        weather = report(live = false); shown.settle()
        shown.says("Cached")
        weather = Weather.Unavailable(WeatherProblem.TooMany); shown.settle()
        shown.says("Weather is busy")
        shown.silent("24°C")
    }

    @Test fun nothingIsCutOnTheNarrowestCard() {
        fun long(place: String) =
            report(hour(0, -23.0, Weather.Sky.Storm, "Heavy rain, thunder", 12.4, 100, 33f), place = place)
        // 16:9 phones have the smallest card of all. The whole name of a long town, too.
        card("weather-long", long("Thiruvananthapuram"), 470).texts().forEach { (text, laid) -> assertFalse(text, cut(laid)) }
        show("weather-long-big-text", 470, 180) {
            TextSize(1.15f) { WeatherCard(long("Bengaluru"), Modifier.fillMaxSize()) {} }
        }.texts().filter { "°" in it.first }.forEach { (text, laid) -> assertFalse(text, cut(laid)) }
        card("weather-usual-narrow", report(), 470).texts().forEach { (text, laid) -> assertFalse(text, cut(laid)) }
    }

    private class Source(override val now: Weather, override val busy: Boolean = false) : WeatherSource {
        var asked = 0
        override fun refresh() { asked++ }
    }

    private fun page(name: String, weather: Weather, width: Int = 1500, height: Int = 660, source: Source = Source(weather), onAllow: () -> Unit = {}) =
        show(name, width, height) { DeckTheme { WeatherScreen(source, Modifier.fillMaxSize(), onAllow) } }

    @Test fun thePageShowsHoursAndCredit() {
        val shown = page("weather-page", report())
        listOf("Bengaluru", "Rain this hour", "Not supplied here", "Feels like", "25°C", "Humidity", "62%", "Live, updated", "Test Weather",
            "Test licence", "OpenStreetMap").forEach { shown.says(it) }
        val some = report(hour(0, mm = 0.6, chance = 40), (1..30).map { hour(it, 20.0 + it % 9, Weather.Sky.Rain, "Rain", it / 4.0, it * 3, hours = if (it > 20) 6 else 1) })
        page("weather-page-rain", some).says("40%")
        page("weather-page-small", some, 1000, 620)
        page("weather-page-rate", Weather.Unavailable(WeatherProblem.TooMany)).says("asks for a pause")
    }

    @Test fun thePageHelps() {
        var allowed = 0
        page("weather-page-locked", Weather.Unavailable(WeatherProblem.NotAllowed)) { allowed++ }.tap("Allow location")
        assertEquals(1, allowed)
        page("weather-page-kept-locked", report(live = false, problem = WeatherProblem.NotAllowed)) { allowed++ }.tap("Allow location")
        assertEquals("also with a kept forecast", 2, allowed)
        val down = Source(Weather.Unavailable(WeatherProblem.Down))
        page("weather-page-down", down.now, source = down).tap("Try again")
        assertEquals(1, down.asked)
    }

    @Test fun aTapOpensThePage() {
        var opened = 0
        show("weather-tap", 560, 180) { WeatherCard(report(), Modifier.fillMaxSize()) { opened++ } }.tap(200f, 90f)
        assertEquals(1, opened)
    }
}
