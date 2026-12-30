package app.tourdeck

import app.tourdeck.PhoneLink.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhoneLinkTest {
    @Before fun fresh() {
        PhoneLink.onPicked(0)
        PhoneLink.onStartedByUser()
    }

    @Test fun retriesThenGivesUp() {
        repeat(4) {
            assertNotNull(PhoneLink.nextRetryDelayMs())
            assertEquals(Problem.RETRYING, PhoneLink.problem.value)
        }
        assertNull(PhoneLink.nextRetryDelayMs())
        assertEquals(Problem.GAVE_UP, PhoneLink.problem.value)
    }

    @Test fun aConnectionStartsTheCountAgain() {
        repeat(4) { PhoneLink.nextRetryDelayMs() }
        PhoneLink.onConnected()
        assertEquals(Problem.NONE, PhoneLink.problem.value)
        assertNotNull(PhoneLink.nextRetryDelayMs())
    }

    @Test fun aServerThatWentDownWithTheSessionIsDialledUntilItIsBack() {
        PhoneLink.nextRetryDelayMs()
        repeat(12) {
            PhoneLink.onServerOff()
            assertEquals(Problem.RETRYING, PhoneLink.problem.value)
            assertNotNull(PhoneLink.delayAfterRefusalMs())
        }
        PhoneLink.onServerOff()
        assertEquals(Problem.SERVER_OFF, PhoneLink.problem.value)
        assertNull(PhoneLink.delayAfterRefusalMs())
    }

    @Test fun aServerThatWasNeverOnIsReportedAtOnce() {
        PhoneLink.onServerOff()
        assertEquals(Problem.SERVER_OFF, PhoneLink.problem.value)
        assertNull(PhoneLink.delayAfterRefusalMs())
    }

    @Test fun nothingIsDialledAfterTheUserStopped() {
        PhoneLink.nextRetryDelayMs()
        PhoneLink.onServerOff()
        PhoneLink.onStartedByUser()
        assertNull(PhoneLink.delayAfterRefusalMs())
    }

    /** Otherwise the page waits for ever for a dial that nobody makes. */
    @Test fun reconnectingEndsWhenNobodyDialsAnyMore() {
        PhoneLink.nextRetryDelayMs()
        PhoneLink.onRetriesCalledOff(now = 0)
        assertEquals(Problem.STOPPED, PhoneLink.problem.value)
        assertTrue(PhoneLink.isOver)
        assertNull(PhoneLink.delayAfterRefusalMs())
        repeat(4) { assertNotNull(PhoneLink.nextRetryDelayMs()) }
    }

    @Test fun callingOffLeavesEverythingElseAsItIs() {
        PhoneLink.onRetriesCalledOff(now = 0)
        assertEquals(Problem.NONE, PhoneLink.problem.value)
        PhoneLink.onServerOff()
        PhoneLink.onRetriesCalledOff(now = 0)
        assertEquals(Problem.SERVER_OFF, PhoneLink.problem.value)
    }

    @Test fun aSessionTheReceiverGaveUpIsNotDialledAgain() {
        PhoneLink.onGivenUp()
        assertTrue(PhoneLink.isOver)
        assertNull(PhoneLink.delayAfterRefusalMs())
        PhoneLink.onStartedByUser()
        assertFalse(PhoneLink.isOver)
    }

    @Test fun aSessionLostBehindTheDashboardWaitsForTheRider() {
        PhoneLink.onLostUnseen(now = 1_000)
        assertEquals(Problem.STOPPED, PhoneLink.problem.value)
        assertNull(PhoneLink.delayAfterRefusalMs())
        PhoneLink.onPicked(now = 5_000)
        PhoneLink.onServerOff()
        assertEquals("the server is on its way back", Problem.RETRYING, PhoneLink.problem.value)
        assertNotNull(PhoneLink.delayAfterRefusalMs())
    }

    @Test fun longAfterItTheServerIsReportedAtOnce() {
        PhoneLink.onLostUnseen(now = 1_000)
        PhoneLink.onPicked(now = 62_000)
        PhoneLink.onServerOff()
        assertEquals(Problem.SERVER_OFF, PhoneLink.problem.value)
    }

    /** At most 16 dials after a lost session: 4 for a silent server, 12 for one that is down. */
    @Test fun dialsEndByThemselves() {
        var dials = 0
        while (PhoneLink.nextRetryDelayMs() != null) {
            dials++
            assertTrue(dials <= 4)
        }
        PhoneLink.onStartedByUser()
        PhoneLink.nextRetryDelayMs()
        dials = 0
        while (true) {
            PhoneLink.onServerOff()
            PhoneLink.delayAfterRefusalMs() ?: break
            dials++
            assertTrue(dials <= 12)
        }
        assertTrue(PhoneLink.isOver)
    }
}
