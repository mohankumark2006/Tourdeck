package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    // Two kilometre-long legs: north, then east.
    private val a = Point(0.0, 0.0)
    private val b = Point(0.009, 0.0)
    private val c = Point(0.009, 0.009)
    private val leg = Route.distance(a, b)
    private val route = Route(listOf(a, b, c), emptyList(), doubleArrayOf(0.0, leg), doubleArrayOf(60.0, 120.0))

    @Test fun findsThePlaceOnTheRoute() {
        val match = route.match(Point(0.0045, 0.0001), 0.0)
        assertEquals(leg / 2, match.along, 1.0)
        assertEquals(11.0, match.offBy, 1.0)
    }

    @Test fun seesWhenTheDriverLeft() = assertTrue(route.match(Point(0.0045, 0.005), 0.0).offBy > Route.OFF_ROUTE)

    @Test fun countsTimeLeft() {
        assertEquals(180.0, route.secondsLeft(0.0), 0.1)
        assertEquals(60.0, route.secondsLeft(leg + (route.metres - leg) / 2), 1.0)
    }

    @Test fun writesDistancesAndTimes() {
        assertEquals("350 m", distanceText(348.0))
        assertEquals("12 km", distanceText(12_300.0))
        assertEquals("1 h 5 min", durationText(3900.0))
    }
}
