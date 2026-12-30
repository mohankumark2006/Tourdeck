package app.tourdeck.os

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The answer to a long route has megabytes. The thread that asked has to stay free while it is unpacked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class AnswersOffTheMainThreadTest {
    @After fun end() {
        MapServices.fetch = MapServices::download
        MetNorway.fetch = Http::get
    }

    /** Whether something else got its turn on the asking thread. The answers here come at once, so only the unpacking can let it. */
    private fun staysFree(ask: suspend () -> Unit): Boolean = runBlocking {
        var turn = false
        launch { turn = true }
        ask()
        turn
    }

    @Test fun routesAndPlaces() {
        MapServices.fetch = { MapServices.Answer(200, FakeMaps.routes()) }
        assertTrue(staysFree { assertEquals("Ok", MapServices.ask("x").json.getString("code")) })
    }

    @Test fun weather() {
        val hour = """{"time":"2026-12-30T12:00:00Z","data":{"instant":{"details":{"air_temperature":24.0}},"next_1_hours":{"summary":{"symbol_code":"cloudy"},"details":{}}}}"""
        MetNorway.fetch = { _, _ -> Http.Answer(200, """{"properties":{"timeseries":[$hour]}}""", emptyMap()) }
        assertTrue(staysFree { assertEquals(24.0, (MetNorway.ask(Point(12.97, 77.59), null) as WeatherProvider.Answer.New).forecast.hours.single().celsius, 0.0) })
    }
}
