package app.tourdeck.os

import app.tourdeck.os.FakeMaps.Companion.trip
import app.tourdeck.os.FakeMaps.Companion.trips
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URLDecoder

/** Providers behind one door: who is asked for what, and what the app makes of a motorcycle server's answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class RoutingTest {
    private val start = Point(12.0, 77.0)
    private val asked = mutableListOf<String>()

    @Before fun begin() {
        Routing.budget = RequestBudget(0, 1000)
        Routing.providers = listOf(ValhallaRoutes("https://routes.test/"), OsrmRoutes)
    }
    @After fun end() {
        MapServices.fetch = MapServices::download
        Routing.budget = RequestBudget()
        Routing.providers = Routing.standard()
    }

    /** The answers in their order. The last one stays. */
    private fun answers(vararg bodies: String, code: Int = 200) {
        asked.clear()
        MapServices.fetch = {
            asked += URLDecoder.decode(it, "UTF-8")
            MapServices.Answer(code, bodies[(asked.size - 1).coerceAtMost(bodies.lastIndex)])
        }
    }
    private fun routes(others: Boolean = true, heading: Float? = null, profile: TravelProfile = TravelProfile.Motorcycle) =
        runBlocking { Routing.routes(RouteRequest(start, FakeMaps.END.point, profile, others, heading)) }
    private fun problem(): MapProblem {
        try { routes() } catch (e: MapException) { return e.problem }
        fail("should not have an answer"); error("")
    }

    @Test fun motorcyclesNeedAServerOfTheirOwn() {
        assertEquals(TravelProfile.entries, Routing.profiles)
        Routing.providers = listOf(OsrmRoutes)
        assertEquals(listOf(TravelProfile.Car), Routing.profiles)
        answers(FakeMaps.routes())
        assertEquals("no car route in its place", MapProblem.NoRoute, problem())
        assertEquals(0, asked.size)
    }

    @Test fun readsAMotorcycleRoute() {
        answers(trips(trip(toll = true)))
        val route = routes().single()
        assertEquals(2002.0, route.metres, 10.0)
        assertEquals(120.0, route.seconds, 0.0)
        assertEquals(listOf("Turn right onto East Road", "Arrive at your destination"), route.turns.map { it.text })
        assertEquals("right", route.turns[0].modifier)
        assertEquals(1002.0, route.turns[0].at, 5.0)
        assertEquals(TravelProfile.Motorcycle, route.profile)
        assertEquals(true, route.facts.tolls)
        assertEquals(false, route.facts.timeLimits)
        assertTrue(asked.single(), asked.single().startsWith("https://routes.test/route?json={") && "\"costing\":\"motorcycle\"" in asked.single())
    }

    @Test fun whatTheServerDoesNotSayStaysUnknown() {
        answers(trips(trip().replace("""{"has_toll":false,"has_time_restrictions":false}""", "{}")))
        val route = routes().single()
        assertNull(route.facts.tolls)
        assertFalse("toll" in routeNote(route, route))
        answers(FakeMaps.routes())
        assertNull("OSRM never says it", routes(profile = TravelProfile.Car).single().facts.tolls)
    }

    @Test fun roadsWithClosingHoursAreAskedForAgainForNow() {
        answers(trips(trip(hours = true), trip(seconds = 90, east = 77.02)), trips(trip(seconds = 70, east = 77.03)))
        val routes = routes()
        assertEquals(2, asked.size)
        assertFalse("date_time" in asked[0])
        assertTrue(asked[1], "\"date_time\":{\"type\":0}" in asked[1])
        assertEquals("the open one is first", 140.0, routes[0].seconds, 0.0)
        assertEquals(3, routes.size)
    }

    @Test fun withoutTheSecondAnswerTheFirstOneSaysWhatItKnows() {
        answers(trips(trip(hours = true)))
        val fine = MapServices.fetch
        MapServices.fetch = { if (asked.size == 1) throw java.net.SocketTimeoutException() else fine(it) }
        val route = routes().single()
        assertTrue("Some roads close at certain hours" in routeNote(route, route))
    }

    @Test fun aNewRouteOnTheWayIsForNowAndForTheDirection() {
        answers(trips())
        routes(others = false, heading = 91.4f)
        assertTrue(asked.single(), "\"heading\":91" in asked[0] && "date_time" in asked[0] && "alternates" !in asked[0])
    }

    @Test fun aRoundaboutKeepsTheWordsOfTheServer() {
        answers(trips(trip(type = 26).replace("Turn right onto East Road.", "Enter the roundabout and take the 2nd exit onto East Road.")))
        val turn = routes().single().turns[0]
        assertEquals(TurnKind.Roundabout, turn.kind)
        assertEquals("Enter the roundabout and take the 2nd exit onto East Road", turn.text)
        answers(trips(trip().replace("Turn right onto East Road.", "")))
        assertEquals("nothing is made up", NO_WORDS, routes().single().turns[0].text)
    }

    @Test fun osrmWithoutADirectionIsNotGuessed() {
        answers(FakeMaps.routes(FakeMaps.line().replace("\"type\":\"turn\",\"modifier\":\"right\"", "\"type\":\"turn\"")))
        assertEquals(NO_WORDS, routes(profile = TravelProfile.Car).single().turns[0].text)
        answers(FakeMaps.routes(FakeMaps.line().replace("\"type\":\"turn\"", "\"exit\":3,\"type\":\"roundabout\"")))
        val turn = routes(profile = TravelProfile.Car).single().turns[0]
        assertEquals("At the roundabout, take exit 3 onto East Road", turn.text)
        assertEquals(TurnKind.Roundabout, turn.kind)
    }

    @Test fun osrmAsksAgainWhenTheRoadPointsAnotherWay() {
        asked.clear()
        MapServices.fetch = {
            asked += it
            if ("bearings" in it) MapServices.Answer(400, """{"code":"NoSegment"}""") else MapServices.Answer(200, FakeMaps.routes())
        }
        assertEquals(1, routes(others = false, heading = 90f, profile = TravelProfile.Car).size)
        assertEquals(2, asked.size)
    }

    @Test fun failuresOfTheMotorcycleServer() {
        answers("""{"error_code":442}""", code = 400); assertEquals(MapProblem.NoRoute, problem())
        answers("""{"error_code":171}""", code = 400); assertEquals(MapProblem.NoRoad, problem())
        answers("""{"error_code":100}""", code = 400); assertEquals(MapProblem.BadAnswer, problem())
        answers("busy", code = 503); assertEquals(MapProblem.Busy, problem())
        answers("{}"); assertEquals(MapProblem.BadAnswer, problem())
        answers(trips(trip().replace("\"begin_shape_index\":1", "\"begin_shape_index\":99"))); assertEquals(MapProblem.BadAnswer, problem())
        answers(trips(trip().replace(Regex("\"shape\":\"[^\"]*\""), "\"shape\":\"_\""))); assertEquals(MapProblem.BadAnswer, problem())
    }

    @Test fun theLineComesOutAsItWentIn() {
        val points = listOf(Point(12.971599, 77.594566), Point(-33.5, -70.123456), Point(0.0, 0.0))
        assertEquals(points, ValhallaRoutes.decode(FakeMaps.pack(points)))
    }

    @Test fun theDifferencesAreOnlyRealOnes() {
        answers(trips(trip(toll = true), trip(seconds = 90, east = 77.02)))
        val (best, other) = routes()
        assertTrue(routeNote(best, best).startsWith("Via Test Road, East Road  •  Has tolls\nMotorcycle route."))
        assertTrue(routeNote(other, best), routeNote(other, best).startsWith("Via Test Road, East Road  •  1 min longer  •  1.2 km farther  •  No tolls\n"))
    }

    @Test fun neverMoreQuestionsThanTheServersAllow() {
        var now = 0L
        val budget = RequestBudget(0, 6) { now }
        runBlocking { repeat(6) { now += 1_000; budget.take() } }
        assertEquals(MapProblem.Busy, try { runBlocking { budget.take() }; null } catch (e: MapException) { e.problem })
        now += 56_000
        runBlocking { budget.take() }
        // A second question at once waits for its second.
        val slow = RequestBudget(300, 6) { System.nanoTime() / 1_000_000 }
        val began = System.nanoTime()
        runBlocking { slow.take(); slow.take() }
        assertTrue((System.nanoTime() - began) / 1_000_000 >= 295)
    }
}
