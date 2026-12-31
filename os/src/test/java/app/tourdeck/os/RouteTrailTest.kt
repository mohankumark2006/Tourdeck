package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the route is cut for the map, with numbers only. */
class RouteTrailTest {
    /** Straight north, a point every hundred metres or so. */
    private fun route(points: Int) = Route(
        List(points) { Point(12.0 + it * 0.0009, 77.0) }, emptyList(), doubleArrayOf(0.0), doubleArrayOf(60.0)
    )

    @Test fun aPartOfTheRouteBeginsAndEndsExactlyWhereAsked() {
        val line = route(11)
        val part = line.part(150.0, 420.0)
        assertEquals(150.0, Route.distance(line.points[0], part.first()), 0.01)
        assertEquals(420.0, Route.distance(line.points[0], part.last()), 0.01)
        assertEquals("both ends and the points between", 5, part.size)
        assertEquals("all of it is the line itself", line.points, line.part(0.0, line.metres))
        assertEquals(line.points, line.part(-50.0, line.metres + 50))
        assertTrue(line.part(300.0, 300.0).isEmpty())
        assertTrue(line.part(0.0, 0.0).isEmpty())
    }

    @Test fun aShortRouteIsOneStretch() {
        val window = TrailWindow.around(0.0, 1900.0)
        assertEquals(TrailWindow(0.0, 1900.0), window)
        for (at in 0..1900) assertTrue(window.fits(at.toDouble(), 1900.0))
    }

    @Test fun onALongRideTheStretchChangesSeldomAndNeverInView() {
        val metres = 300_000.0
        var window = TrailWindow.around(0.0, metres)
        var changes = 0
        var at = 0.0
        while (at <= metres) {
            if (!window.fits(at, metres)) {
                val old = window
                window = TrailWindow.around(at, metres)
                changes++
                assertTrue("far ahead, or the end", old.to - at > 1100 || old.to == metres)
                assertTrue("behind the fade", at - window.from >= 400)
            }
            val (begin, end) = window.fade(at)
            assertTrue("inside the stretch", end in 0f..1f && (begin >= 0f || window.from == 0.0))
            assertTrue(begin < end)
            at += 20
        }
        assertTrue("$changes changes in 300 km", changes in 150..230)
    }

    @Test fun nothingIsDimBeforeTheStart() {
        val (_, end) = TrailWindow.around(0.0, 5000.0).fade(0.0)
        assertEquals(0f, end)
    }
}
