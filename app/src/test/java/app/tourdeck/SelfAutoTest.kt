package app.tourdeck

import app.tourdeck.PhoneLink.Problem
import app.tourdeck.connection.CommManager.ConnectionState
import app.tourdeck.os.SelfAutoState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The rules between TOUR DECK OS and Self Auto. */
class SelfAutoTest {
    private val fresh = ConnectionState.Disconnected()
    private val ended = ConnectionState.Disconnected(hadPhysicalConnection = true)
    private val refused = ConnectionState.Error("refused")

    @Before @After fun reset() {
        PhoneLink.onStartedByUser()
        SelfAuto.onPicked()
    }

    private fun state(link: ConnectionState, problem: Problem = Problem.NONE, phone: Boolean = true) =
        SelfAuto.stateOf(link, problem, phone)

    /** The rider's choice in Settings, and the dashboard as before. */
    @Test fun aLostSessionWaitsWhereItShould() {
        assertFalse(SelfAuto.waitsForRider)
        SelfAuto.onDashboardShown()
        assertTrue(SelfAuto.waitsForRider)
    }

    @Test fun nothingIsClaimedBeforeSelfAutoWasUsed() {
        assertEquals(SelfAutoState.Off, state(fresh))
        assertEquals(SelfAutoState.Off, state(refused))
    }

    @Test fun startingLastsUntilTheHandshakeIsDone() {
        listOf(ConnectionState.Connecting, ConnectionState.Connected, ConnectionState.StartingTransport)
            .forEach { assertEquals("$it", SelfAutoState.Starting, state(it)) }
        listOf(ConnectionState.HandshakeComplete, ConnectionState.TransportStarted)
            .forEach { assertEquals("$it", SelfAutoState.Connected, state(it)) }
    }

    /** Every dial goes through Connecting and Error; the rider sees one steady word. */
    @Test fun reconnectingDoesNotFlickerBetweenDials() {
        listOf(ended, ConnectionState.Connecting, refused, ConnectionState.Connected).forEach {
            assertEquals("$it", SelfAutoState.Reconnecting, state(it, Problem.RETRYING))
        }
        assertEquals(SelfAutoState.Connected, state(ConnectionState.TransportStarted, Problem.RETRYING))
    }

    @Test fun whatNeedsTheRiderIsTold() {
        assertEquals(SelfAutoState.ServerOff, state(refused, Problem.SERVER_OFF))
        assertEquals(SelfAutoState.Failed, state(ended, Problem.GAVE_UP))
        assertEquals(SelfAutoState.Disconnected, state(refused, Problem.STOPPED))
        assertEquals(SelfAutoState.Disconnected, state(ended))
    }

    /** The notes about this phone's own server say nothing about a phone on a cable. */
    @Test fun anotherPhoneIsNotJudgedByThisPhonesServer() {
        Problem.entries.forEach { assertEquals("$it", SelfAutoState.Off, state(fresh, it, phone = false)) }
        assertEquals(SelfAutoState.Connected, state(ConnectionState.TransportStarted, Problem.SERVER_OFF, phone = false))
    }

    @Test fun selfAutoStaysBehindTheDashboardUntilItIsPicked() {
        SelfAuto.onDashboardShown()
        assertTrue(SelfAuto.holdsScreenBack(loopback = true))
        assertFalse("a phone on a cable", SelfAuto.holdsScreenBack(loopback = false))
        SelfAuto.onPicked()
        assertFalse(SelfAuto.holdsScreenBack(loopback = true))
    }

    @Test fun theServiceEndsOnlyWhenItHasNothingToDo() {
        fun idle(link: ConnectionState, problem: Problem = Problem.NONE, phone: Boolean = true) =
            SelfAuto.isIdle(link, problem, phone)
        assertFalse("Self Auto is in front", idle(ended))
        SelfAuto.onDashboardShown()
        assertTrue(idle(ended))
        assertTrue(idle(refused, Problem.SERVER_OFF))
        assertFalse("still dialling", idle(ended, Problem.RETRYING))
        assertFalse("waiting for another phone", idle(ended, phone = false))
        listOf(ConnectionState.Connecting, ConnectionState.Connected, ConnectionState.StartingTransport,
            ConnectionState.HandshakeComplete, ConnectionState.TransportStarted).forEach { assertFalse("$it", idle(it)) }
    }

    @Test fun afterTheEndOfTheProcessOnlyTheRiderStartsIt() {
        for (mode in ConnectMode.values()) {
            assertTrue("$mode", SelfAuto.endsAfterRestart(mode, carUnit = false, connected = false))
            assertFalse("$mode", SelfAuto.endsAfterRestart(mode, carUnit = false, connected = true))
        }
        assertFalse("a car unit waits for its phone", SelfAuto.endsAfterRestart(ConnectMode.WIRELESS, carUnit = true, connected = false))
    }
}
