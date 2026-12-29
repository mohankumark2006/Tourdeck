package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootTimelineTest {
    private fun BootTimeline.run(ms: Long, frame: Long = 16) = repeat((ms / frame).toInt()) { advance(frame) }
    private fun BootTimeline.allDone() = BootStep.entries.forEach(::done)

    @Test fun aFastStartIsNotHeldUp() {
        val boot = BootTimeline().apply { allDone() }
        boot.run(960)
        assertFalse(boot.finished)
        boot.run(96)
        assertTrue(boot.finished)
    }

    @Test fun theLineStopsWhereTheWorkStops() {
        val boot = BootTimeline().apply { done(BootStep.DashboardDrawn) }
        boot.run(2000)
        assertEquals(1f / BootStep.entries.size, boot.line, 0.001f)
        assertFalse(boot.finished)
        boot.allDone()
        boot.run(500)
        assertEquals(1f, boot.line, 0f)
        assertTrue(boot.finished)
    }

    @Test fun workThatNeverEndsDoesNotLockTheDriverOut() {
        val boot = BootTimeline()
        boot.run(BootTimeline.LIMIT_MS + 16)
        assertTrue(boot.finished)
        assertEquals("the line does not pretend", 0f, boot.line, 0f)
    }

    @Test fun theSameStepCountsOnce() {
        val boot = BootTimeline()
        repeat(3) { boot.done(BootStep.MapReady) }
        boot.run(1500)
        assertEquals(1f / BootStep.entries.size, boot.line, 0.001f)
    }

    @Test fun aStalledFrameSkipsNothing() {
        val boot = BootTimeline()
        boot.run(160)
        val before = boot.time
        boot.advance(700)
        assertTrue(boot.time - before <= 50)
    }

    @Test fun theLightWaitsForTheFirstCalmFrame() {
        val boot = BootTimeline()
        boot.advance(200)
        boot.advance(100)
        assertEquals(0, boot.time)
        boot.advance(16)
        assertEquals(16, boot.time)
    }

    @Test fun aSlowPhoneStillGetsItsBootScreen() {
        val boot = BootTimeline().apply { allDone() }
        boot.run(2400, frame = 60)
        assertTrue(boot.finished)
    }

    @Test fun withAnimationsOffThePictureStandsStill() {
        val boot = BootTimeline(still = true)
        assertEquals(1f, boot.part(620, 350), 0f)
        boot.allDone()
        boot.advance(300)
        assertFalse("long enough to not flicker", boot.finished)
        boot.advance(300)
        assertTrue(boot.finished)
    }
}
