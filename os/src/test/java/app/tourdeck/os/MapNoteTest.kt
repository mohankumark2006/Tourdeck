package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Test

/** What the map says about itself, and how close it looks. The map library itself only runs on a device. */
class MapNoteTest {
    private fun note(
        gps: Drive.Gps = Drive.Gps.Live, known: Boolean = true, driving: Boolean = false,
        online: Boolean = true, loaded: Boolean = true, failed: Boolean = false
    ) = mapNote(gps, known, driving, online, loaded, failed)

    @Test fun loadsAndIsQuietWhenAllIsWell() {
        assertEquals(MapNote.Loading, note(loaded = false))
        assertEquals(MapNote.None, note())
    }

    @Test fun saysWhyItIsEmpty() {
        assertEquals(MapNote.NeedsInternet, note(online = false, loaded = false))
        assertEquals("without internet that is the reason", MapNote.NeedsInternet, note(online = false, loaded = false, failed = true))
        assertEquals(MapNote.Failed, note(loaded = false, failed = true))
        assertEquals("a failed tile does not hide a loaded map", MapNote.None, note(failed = true))
        assertEquals(MapNote.PartsMissing, note(online = false))
    }

    @Test fun positionComesFirst() {
        assertEquals(MapNote.Position, note(Drive.Gps.Searching, known = false, online = false))
        assertEquals(MapNote.Position, note(Drive.Gps.Off))
        assertEquals("also on the way", MapNote.Position, note(Drive.Gps.NotAllowed, driving = true))
        assertEquals(MapNote.SignalLost, note(Drive.Gps.Lost))
        assertEquals("the guidance card says it", MapNote.None, note(Drive.Gps.Lost, driving = true))
    }

    @Test fun looksFartherAheadAtSpeedWithoutPumping() {
        val slow = ridingZoom(30, 16.5)
        val middle = ridingZoom(55, slow)
        val fast = ridingZoom(95, middle)
        assertEquals(true, slow > middle && middle > fast)
        assertEquals(middle, ridingZoom(45, middle), 0.0)
        assertEquals(slow, ridingZoom(45, slow), 0.0)
        assertEquals(fast, ridingZoom(85, fast), 0.0)
        assertEquals(middle, ridingZoom(85, middle), 0.0)
        assertEquals(slow, ridingZoom(20, fast), 0.0)
    }
}
