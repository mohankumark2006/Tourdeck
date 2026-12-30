package app.tourdeck.os

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException

/** What the app makes of the answers of the search and route services. All answers are test data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class MapServicesTest {
    private val start = Point(12.0, 77.0)
    private var url = ""

    @Before fun begin() { Routing.budget = RequestBudget(0, 1000) }
    @After fun end() { MapServices.fetch = MapServices::download; Routing.budget = RequestBudget() }

    private suspend fun ask(from: Point, to: Point, others: Boolean = true) =
        Routing.routes(RouteRequest(from, to, TravelProfile.Car, others))

    private fun answer(body: String, code: Int = 200) { MapServices.fetch = { url = it; MapServices.Answer(code, body) } }

    private fun problem(ask: suspend () -> Any): MapProblem {
        try {
            runBlocking { ask() }
        } catch (e: MapException) {
            return e.problem
        }
        fail("should not have an answer")
        error("")
    }

    private fun search(text: String = "fuel") = runBlocking { MapServices.search(text, start) }
    private fun routes(to: Point = FakeMaps.END.point) = runBlocking { ask(start, to) }

    @Test fun aTownOrElseItsAreaIsNamed() {
        val asked = mutableListOf<String>()
        fun town(city: String, near: String) = runBlocking {
            asked.clear()
            MapServices.fetch = { asked += it; MapServices.Answer(200, """{"features":[${if ("layer=city" in it) city else near}]}""") }
            MapServices.town(Point(13.0812, 80.2745))
        }
        assertEquals("Testville", town("""{"properties":{"name":"Testville"}}""", ""))
        assertEquals("rough, and once", listOf("https://photon.komoot.io/reverse?lat=13.08&lon=80.27&lang=en&layer=city&radius=30"), asked)
        assertEquals("Test Taluk", town("", """{"properties":{"name":"A Bridge","county":"Test Taluk","state":"Teststate"}}"""))
        assertEquals("the sea", null, town("", ""))
    }

    @Test fun readsPlaces() {
        answer(FakeMaps.places(FakeMaps.place("Pump", 77.1, 12.1, ""","housenumber":"4","street":"Main Road","city":"Testville","country":"Testland"""")))
        val place = search("a b&c").single()
        assertEquals("Pump", place.name)
        assertEquals("4 Main Road, Testville, Testland", place.detail)
        assertEquals("Fuel station", place.kind)
        assertEquals(Point(12.1, 77.1), place.point)
        assertTrue(url, url.endsWith("&lat=12.00&lon=77.00&q=a+b%26c"))
    }

    @Test fun nothingFoundIsAnAnswer() {
        answer(FakeMaps.places())
        assertTrue(search().isEmpty())
    }

    @Test fun brokenPlacesAreLeftOut() {
        answer(FakeMaps.places(
            FakeMaps.place(null, 77.1, 12.1), FakeMaps.place("No position", "null", "null"), FakeMaps.place("Not on Earth", 277.0, 95.0),
            """{"properties":{"name":"No geometry"}}""", FakeMaps.place("Good", 77.1, 12.1)
        ))
        assertEquals(listOf("Good"), search().map { it.name })
    }

    @Test fun twoSidesOfOneStopAreOnePlaceButTwoPumpsAreTwo() {
        answer(FakeMaps.places(FakeMaps.place("Pump", 77.1, 12.1), FakeMaps.place("Pump", 77.1001, 12.1), FakeMaps.place("Pump", 77.2, 12.1)))
        assertEquals(2, search().size)
    }

    @Test fun readsARoute() {
        answer(FakeMaps.routes())
        val route = routes().single()
        assertEquals(2002.0, route.metres, 10.0)
        assertEquals(120.0, route.seconds, 0.0)
        assertEquals(listOf("Turn right onto East Road", "Arrive at your destination"), route.turns.map { it.text })
        assertEquals(1002.0, route.turns[0].at, 5.0)
        assertFalse(route.endsShort)
    }

    @Test fun readsAlternativesOnlyWhenThereAreSome() {
        answer(FakeMaps.routes(FakeMaps.line("North Road, North Road"), FakeMaps.line("South Road", 90)))
        assertEquals(listOf("North Road", "South Road"), routes().map { it.via })
        assertTrue("alternatives" in url)
        runBlocking { ask(start, FakeMaps.END.point, others = false) }
        assertFalse("a new route on the way needs only one", "alternatives" in url)
    }

    /** The service itself answers with a road in another country, as if nothing were wrong. */
    @Test fun aPlaceWithoutARoadGetsNoRoute() {
        answer(FakeMaps.routes())
        assertEquals(MapProblem.NoRoad, problem { ask(start, Point(-40.0, 72.0)) })
        assertEquals("also far from the first road", MapProblem.NoRoad, problem { ask(Point(13.0, 77.0), FakeMaps.END.point) })
    }

    @Test fun aWalkFromTheRoadIsTold() {
        answer(FakeMaps.routes())
        val route = routes(Point(12.018, 77.0092)).single()
        assertTrue(route.endsShort)
        assertEquals(1002.0, route.short, 5.0)
    }

    @Test fun impossiblePlacesAreNotAskedFor() {
        answer(FakeMaps.routes())
        assertEquals(MapProblem.NoRoad, problem { ask(start, Point(95.0, 77.0)) })
        assertEquals(MapProblem.NoRoad, problem { ask(start, Point(Double.NaN, 77.0)) })
        assertEquals("", url)
    }

    @Test fun everyFailureHasItsOwnReason() {
        val ask = suspend { ask(start, FakeMaps.END.point) }
        MapServices.fetch = { throw SocketTimeoutException() }
        assertEquals(MapProblem.NoInternet, problem(ask))
        answer("Too many", 429)
        assertEquals(MapProblem.Busy, problem(ask))
        answer("<html>", 503)
        assertEquals(MapProblem.Busy, problem(ask))
        answer("""{"code":"NoRoute"}""", 400)
        assertEquals(MapProblem.NoRoute, problem(ask))
        answer("""{"code":"NoSegment"}""", 400)
        assertEquals(MapProblem.NoRoute, problem(ask))
        answer("""{"code":"InvalidValue"}""", 400)
        assertEquals(MapProblem.BadAnswer, problem(ask))
        answer("""{"code":"Ok","routes":[]}""")
        assertEquals(MapProblem.NoRoute, problem(ask))
        // A login page of a hotel, for example.
        answer("<html>Welcome</html>")
        assertEquals(MapProblem.BadAnswer, problem(ask))
    }

    @Test fun aRouteWithHolesIsNotShown() {
        val ask = suspend { ask(start, FakeMaps.END.point) }
        answer("""{"code":"Ok","routes":[{"legs":[{"steps":[{"name":"No time and no line"}]}]}]}""")
        assertEquals(MapProblem.BadAnswer, problem(ask))
        answer("""{"code":"Ok","routes":[{"legs":[{"steps":[]}]}]}""")
        assertEquals(MapProblem.BadAnswer, problem(ask))
        answer("{}")
        assertEquals(MapProblem.BadAnswer, problem { MapServices.search("fuel", null) })
    }
}
