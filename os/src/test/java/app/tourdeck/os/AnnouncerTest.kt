package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncerTest {
    private val said = mutableListOf<String>()
    private val voice = Announcer(said::add)
    private val points = listOf(Point(12.0, 77.0), Point(12.09, 77.0))
    private fun turn(text: String, at: Double, arrive: Boolean = false) = Turn(text, "right", arrive, at)
    private fun route(vararg turns: Turn) = Route(points, turns.toList(), doubleArrayOf(0.0), doubleArrayOf(600.0))
    private fun ride(route: Route, turn: Turn, vararg toNext: Double, speed: Float = 10f, now: Long = 0) =
        toNext.forEach { voice.update(route, turn, it, speed, now) }

    @Test fun onceAheadAndOnceBefore() {
        val turn = turn("Turn right onto East Road", 1000.0)
        ride(route(turn), turn, 900.0, 290.0, 280.0, 310.0, 295.0, 60.0, 45.0, 30.0, 55.0, 48.0)
        assertEquals(listOf("In 300 metres, turn right onto East Road", "Turn right onto East Road"), said)
    }

    @Test fun fasterMeansEarlier() {
        val turn = turn("Take exit 4", 5000.0)
        ride(route(turn), turn, 990.0, 160.0, speed = 33.3f)
        assertEquals(listOf("In 1 kilometre, take exit 4", "Take exit 4"), said)
    }

    @Test fun aNewRouteDoesNotSayTheSameTurnAgain() {
        val old = turn("Turn left", 9000.0)
        ride(route(old), old, 200.0)
        voice.newRoute(5_000)
        // The new route begins later, so the turn is nearer to its start but as far from the end.
        val shorter = Route(listOf(Point(12.045, 77.0), Point(12.09, 77.0)), emptyList(), doubleArrayOf(0.0), doubleArrayOf(300.0))
        val same = turn("Turn left", shorter.metres - (route(old).metres - 9000.0))
        ride(shorter, same, 190.0, now = 5_000)
        assertEquals(1, said.size)
        voice.newRoute(90_000)
        ride(shorter, same, 190.0, now = 90_000)
        assertEquals("a minute later the rider comes back to it", 2, said.size)
    }

    @Test fun twoTurnsAtOnceAreOneSentence() {
        val first = turn("Turn right", 1000.0)
        val second = turn("Turn left onto Main Road", 1030.0)
        val line = route(first, second)
        ride(line, first, 45.0)
        assertEquals(listOf("Turn right, then turn left onto Main Road"), said)
    }

    @Test fun theArrivalIsSaidByTheArrival() {
        val end = turn("Arrive at your destination", 1000.0, arrive = true)
        ride(route(end), end, 240.0, 40.0)
        assertEquals(listOf("In 250 metres, arrive at your destination"), said)
    }

    @Test fun distancesForTheEar() {
        assertEquals("80 metres", Announcer.spoken(83.0))
        assertEquals("350 metres", Announcer.spoken(338.0))
        assertEquals("1 kilometre", Announcer.spoken(980.0))
        assertEquals("1.2 kilometres", Announcer.spoken(1_240.0))
        assertEquals("2 kilometres", Announcer.spoken(2_010.0))
    }
}
