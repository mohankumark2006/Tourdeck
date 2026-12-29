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
}
