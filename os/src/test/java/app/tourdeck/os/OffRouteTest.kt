package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.cos

/** Simulated rides. They say how the rules behave, not how good the GPS of a phone is on a real road. */
class OffRouteTest {
    /** 20 km straight north. */
    private val route = Route((0..200).map { Point(12.0 + it * 0.0009, 77.0) }, emptyList(), doubleArrayOf(0.0), doubleArrayOf(1200.0))
    private val judge = OffRoute()
    private var now = 0L
    private var along = 0.0

    private fun at(north: Double, east: Double) = Point(12.0 + north / 111_320, 77.0 + east / (111_320 * cos(Math.toRadians(12.0))))
    private fun next(north: Double, east: Double, accuracy: Float = 5f, heading: Float? = 0f, seconds: Int = 1): OffRoute.State {
        now += seconds * 1000
        val here = at(north, east)
        val match = route.match(here, along, heading)
        return judge.next(here, match, accuracy, heading, now).also { if (it == OffRoute.State.On) along = match.along }
    }

    @Test fun aTurnAwayIsSeenAfterThreeFixes() {
        next(1000.0, 0.0)
        val said = (1..12).map { next(1000.0, it * 15.0, heading = 90f) }
        assertEquals("55 m is the limit", OffRoute.State.On, said[2])
        assertEquals(OffRoute.State.Off, said[5])
    }

    @Test fun aBadFixTurnsNothing() {
        assertEquals(OffRoute.State.On, next(1000.0, 60.0, accuracy = 28f))
        assertEquals(OffRoute.State.Unsure, next(1010.0, 90.0))
        assertEquals(OffRoute.State.On, next(1020.0, 0.0))
    }

    @Test fun standingBesideTheRoadIsNotLeavingIt() {
        repeat(300) { assertEquals(OffRoute.State.Unsure, next(1000.0 + it % 5, 80.0 + it % 7, heading = null)) }
    }

    @Test fun aServiceRoadGetsMoreTime() {
        val said = (1..12).map { next(1000.0 + it * 10, 70.0) }
        assertEquals(OffRoute.State.Unsure, said[8])
        assertEquals(OffRoute.State.Off, said[9])
    }

    @Test fun aTunnelStartsTheCountAgain() {
        next(1000.0, 200.0, heading = 90f); next(1000.0, 215.0, heading = 90f)
        assertEquals(OffRoute.State.Unsure, next(1000.0, 400.0, heading = 90f, seconds = 60))
    }

    @Test fun ridingBackIsSeenAfter150Metres() {
        next(1000.0, 0.0)
        val said = (0..16).map { next(1000.0 - it * 10, 0.0, heading = 180f) }
        assertEquals(OffRoute.State.Unsure, said[14])
        assertEquals(OffRoute.State.Off, said[16])
        assertEquals("turned round again", OffRoute.State.On, next(840.0, 0.0))
    }

    /** The line leads up a road and back on it. The direction tells the two apart. */
    @Test fun aRouteThatComesBackOnItsOwnRoad() {
        val back = Route(listOf(at(0.0, 0.0), at(1000.0, 0.0), at(0.0, 0.0)), emptyList(), doubleArrayOf(0.0), doubleArrayOf(100.0))
        assertEquals(900.0, back.match(at(900.0, 3.0), 890.0, 0f).along, 2.0)
        assertEquals(1100.0, back.match(at(900.0, 3.0), 990.0, 180f).along, 2.0)
    }

    /**
     * 1000 rides of ten minutes at 60 km/h, exactly on the line, with a GPS error that wanders as it does between
     * houses: 15 m typically, now and then a leap. The number is for the documents too.
     */
    @Test fun falseAlarmsAreRare() {
        val random = Random(7)
        var alarms = 0
        var fixes = 0
        repeat(1000) {
            judge.reset(); along = 0.0
            var x = 0.0
            var y = 0.0
            var alarmed = false
            for (second in 1..600) {
                x = x * 0.95 + random.nextGaussian() * 4.7
                y = y * 0.95 + random.nextGaussian() * 4.7
                val leap = if (random.nextInt(100) == 0) 120.0 else 0.0
                fixes++
                if (next(second * 16.7 + y, x + leap, 15f, (random.nextGaussian() * 10).toFloat().mod(360f)) == OffRoute.State.Off) alarmed = true
            }
            if (alarmed) alarms++
        }
        println("False alarms: $alarms of 1000 rides, $fixes fixes")
        assertTrue("$alarms of 1000", alarms <= 1)
    }

    @Test fun realTurnsAreFoundInTheSameNoise() {
        val random = Random(8)
        val waits = (1..500).map {
            judge.reset(); along = 0.0
            (1..5).forEach { next(1000.0 + it * 12, random.nextGaussian() * 10, 15f) }
            (1..60).first { next(1060.0 + random.nextGaussian() * 10, it * 12 + random.nextGaussian() * 10, 15f, 90f) == OffRoute.State.Off }
        }
        println("Turn seen after ${waits.average()} s on average, ${waits.max()} s at most (43 km/h)")
        assertTrue("${waits.max()}", waits.max() <= 14)
    }

    @Test fun thinkingTakesNoTime() {
        val began = System.nanoTime()
        repeat(2000) { next(it * 5.0, 0.0) }
        println("One fix: ${(System.nanoTime() - began) / 2000 / 1000} microseconds on this computer")
    }
}
