package app.tourdeck

import app.tourdeck.PhoneLink.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class PhoneLinkTest {
    @Before fun fresh() = PhoneLink.onStartedByUser()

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
}
