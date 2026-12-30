package app.tourdeck.os

import app.tourdeck.os.WeatherSamples.CREDIT
import app.tourdeck.os.WeatherSamples.HERE
import app.tourdeck.os.WeatherSamples.HOUR
import app.tourdeck.os.WeatherSamples.NOON
import app.tourdeck.os.WeatherSamples.hour
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** The rules of asking, keeping and showing, with a service, a clock and a place that are all made up. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class WeatherRepositoryTest {
    private val minute = 60_000L
    private var time = NOON + minute
    private var where: Whereabouts = Whereabouts.At(HERE)
    private var online = true
    private var asked = 0
    private var stamps = mutableListOf<String?>()
    private var places = mutableListOf<Point>()
    private var reply: suspend () -> WeatherProvider.Answer = { new() }
    private var towns = 0
    private var town: suspend () -> String? = { "Testville" }
    private val dir: File = Files.createTempDirectory("weather").toFile()

    private fun new(celsius: Double = 24.4) =
        WeatherProvider.Answer.New(Forecast((0..60).map { hour(it, celsius) }), "stamp$asked", time + 20 * minute)

    private val service = object : WeatherProvider {
        override val credit = CREDIT
        override suspend fun ask(at: Point, since: String?): WeatherProvider.Answer {
            asked++; stamps += since; places += at
            return reply()
        }
    }

    private fun repository() = WeatherRepository(
        service, WeatherFile { dir }, { where }, { towns++; town() }, { online }, { time }, { 0 }
    )
    private var weather = repository()

    private fun check(byHand: Boolean = false, netBack: Boolean = false) = runBlocking { weather.check(byHand, netBack) }
    private fun later(minutes: Int) { time += minutes * minute; check() }
    private fun restart() { weather = repository(); check() }
    private val report get() = weather.state as Weather.Report
    private fun breaks(problem: WeatherProblem, pause: Long = 0) { reply = { throw WeatherException(problem, pause) } }
    private fun off(problem: WeatherProblem) = assertEquals(Weather.Unavailable(problem), weather.state)
    /** A place this many km further north. */
    private fun move(km: Double) { where = Whereabouts.At(Point(HERE.lat + km / 111.32, HERE.lng)) }

    @Test fun theFirstAnswerIsLive() {
        assertEquals(Weather.Loading, weather.state)
        check()
        assertEquals("Testville", report.place)
        assertTrue(report.live)
        assertEquals(time, report.updatedAt)
        assertEquals(hour(0), report.now)
        assertEquals("two days, no more", 48, report.next.size)
    }

    @Test fun nobodyAsksAgainBeforeThereIsNews() {
        check()
        repeat(29) { later(1) }
        repeat(5) { check(byHand = true) }
        assertEquals(1, asked)
        later(2)
        assertEquals(2, asked)
        assertEquals("only what changed", "stamp1", stamps.last())
    }

    @Test fun theLongerWaitOfTheServiceCounts() {
        reply = { WeatherProvider.Answer.New(Forecast(listOf(hour(0, hours = 6))), null, NOON + 50 * minute) }
        check()
        later(45)
        assertEquals(1, asked)
        later(5)
        assertEquals(2, asked)
    }

    @Test fun nothingNewMakesTheOldAnswerFreshAgain() {
        check()
        reply = { WeatherProvider.Answer.Same(null) }
        later(31)
        assertEquals(2, asked)
        assertEquals(time, report.updatedAt)
        assertTrue(report.live)
    }

    @Test fun anAnswerSurvivesARestart() {
        check()
        val before = report
        restart()
        assertEquals(before, report)
        assertEquals(1, asked)
    }

    @Test fun aNewAnswerReplacesTheKeptOne() {
        check()
        reply = { new(30.0) }
        later(31)
        restart()
        assertEquals(30.0, report.now.celsius, 0.0)
        assertEquals(2, asked)
    }

    @Test fun theHourMovesOnWithoutAQuestion() {
        check()
        online = false
        later(120)
        assertEquals(NOON + 2 * HOUR, report.now.at)
    }

    @Test fun withoutInternetTheKeptAnswerSaysSo() {
        check()
        val since = time
        online = false
        later(5)
        assertFalse(report.live)
        assertEquals(WeatherProblem.NoInternet, report.problem)
        assertEquals(since, report.updatedAt)
        online = true
        check(netBack = true)
        assertTrue("still good, so nobody asks", report.live)
        assertEquals(1, asked)
    }

    @Test fun aKeptAnswerExpires() {
        check()
        online = false
        later(5 * 60 + 59)
        assertFalse(report.live)
        later(2)
        off(WeatherProblem.NoInternet)
    }

    @Test fun withoutInternetAndWithoutAnAnswerThereIsNoWeather() {
        online = false
        check()
        off(WeatherProblem.NoInternet)
        assertEquals(0, asked)
        online = true
        check(netBack = true)
        assertTrue(report.live)
    }

    @Test fun failuresAreTriedAgainMoreAndMoreRarely() {
        breaks(WeatherProblem.Timeout)
        check()
        off(WeatherProblem.Timeout)
        val tries = mutableListOf<Int>()
        repeat(120) { val before = asked; later(1); if (asked > before) tries += it + 1 }
        assertEquals(listOf(1, 3, 8, 23, 53, 83, 113), tries)
        reply = { new() }
        time += 11_000
        check(byHand = true)
        assertTrue("a tap does not wait", report.live)
    }

    @Test fun aFailureKeepsTheLastAnswer() {
        check()
        breaks(WeatherProblem.Down)
        later(31)
        assertEquals(WeatherProblem.Down, report.problem)
        assertFalse(report.live)
        assertEquals(24.4, report.now.celsius, 0.0)
    }

    @Test fun aRequestedPauseIsKeptEvenAfterARestartAndByImpatientRiders() {
        breaks(WeatherProblem.TooMany, 60 * minute)
        check()
        off(WeatherProblem.TooMany)
        restart()
        repeat(20) { later(2); check(byHand = true); check(netBack = true) }
        assertEquals(1, asked)
        reply = { new() }
        later(21)
        assertEquals(2, asked)
        assertTrue(report.live)
    }

    @Test fun aShortWayIsTheSameWeather() {
        check()
        move(9.0)
        later(15)
        assertEquals(1, asked)
    }

    @Test fun aLongWayBringsNewWeatherButNotAllTheTime() {
        check()
        move(12.0)
        later(5)
        assertEquals("not within ten minutes", 1, asked)
        later(6)
        assertEquals(2, asked)
        assertEquals("another place has no old answer", null, stamps.last())
        assertEquals(2, towns)
        // An hour at 120 km/h, looked at every minute.
        repeat(60) { move(12.0 + it * 2); later(1) }
        assertTrue("$asked", asked in 6..8)
    }

    @Test fun weatherFromElsewhereIsNotShown() {
        check()
        online = false
        move(40.0)
        check()
        off(WeatherProblem.NoInternet)
    }

    @Test fun onlyARoughPlaceLeavesThePhone() {
        where = Whereabouts.At(Point(12.971234, 77.594567))
        check()
        assertEquals(HERE, places.single())
    }

    @Test fun withoutAPlaceItSaysWhy() {
        for (problem in listOf(WeatherProblem.NotAllowed, WeatherProblem.LocationOff, WeatherProblem.NoPlace)) {
            where = Whereabouts.Unknown(problem)
            check()
            off(problem)
        }
        assertEquals(0, asked)
        where = Whereabouts.At(HERE)
        check()
        assertTrue(report.live)
        where = Whereabouts.Unknown(WeatherProblem.LocationOff)
        later(5)
        assertFalse("kept, not live", report.live)
        assertEquals(WeatherProblem.LocationOff, report.problem)
    }

    @Test fun twoLooksAreOneQuestion() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        reply = { gate.await(); new() }
        val first = launch(start = CoroutineStart.UNDISPATCHED) { weather.check() }
        // The files are read on another thread first.
        while (asked == 0) kotlinx.coroutines.delay(5)
        assertTrue(weather.asking)
        repeat(5) { weather.check(byHand = true) }
        gate.complete(Unit)
        first.join()
        assertEquals(1, asked)
        assertFalse(weather.asking)
        assertTrue(report.live)
    }

    @Test fun weatherDoesNotNeedTheNameOfTheTown() {
        town = { throw MapException(MapProblem.Busy) }
        check()
        assertNull(report.place)
        assertTrue(report.live)
    }

    @Test fun aDamagedFileIsNoWeather() {
        check()
        for (text in listOf("", "{", """{"version":9}""", """{"version":1,"hours":[{}]}""")) {
            File(dir, "weather.json").writeText(text)
            val before = asked
            time += minute
            restart()
            assertEquals(text, before + 1, asked)
            assertTrue(report.live)
        }
    }

    @Test fun aClockThatWasSetBackDoesNotStopTheWeather() {
        check()
        time -= 5 * 24 * HOUR
        restart()
        assertEquals(2, asked)
    }

    /** The rider may ask less often than the service allows, never more. */
    @Test fun theWaitIsTheRidersWithinTheLimitsOfTheService() {
        fun questions(every: Long): Int {
            asked = 0
            val mine = WeatherRepository(service, WeatherFile { Files.createTempDirectory("weather").toFile() }, { where }, { null }, { online }, { time }, { 0 }, { every })
            repeat(121) { runBlocking { mine.check() }; time += minute }
            return asked
        }
        reply = { WeatherProvider.Answer.New(Forecast((-10..60).map { hour(it, 20.0) }), "s", time) }
        assertEquals(5, questions(30 * minute))
        assertEquals(3, questions(60 * minute))
        assertEquals("a broken wish does not flood the service", 5, questions(0))
        assertEquals(3, questions(24 * 60 * minute))
    }
}
