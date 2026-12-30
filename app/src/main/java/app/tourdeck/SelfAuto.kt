package app.tourdeck

import app.tourdeck.connection.CommManager.ConnectionState
import app.tourdeck.os.DeckSettings
import app.tourdeck.os.SelfAutoState

/**
 * The rules between the two experiences: what Self Auto is doing, which of the two the rider chose last, and what that
 * allows. The receiver keeps its own rules for everything else.
 */
object SelfAuto {
    /**
     * The rider was on the dashboard last, also while one of its pages such as Trips lies on it. A lost session is not
     * dialled again then: Android Auto would come up over the dashboard. Without our picture it even opens a page of its own.
     */
    @Volatile var onDashboard = false
        private set

    fun onDashboardShown() { onDashboard = true }

    /** After a session that broke off: nobody dials until the rider picks Self Auto, because of where they are or by choice. */
    val waitsForRider get() = onDashboard || !DeckSettings.reconnect.value

    /** The rider picked Self Auto, or is looking at it. */
    fun onPicked() { onDashboard = false }

    /** [phone]: Android Auto of this phone. Only there does [PhoneLink] keep dialling. */
    fun stateOf(link: ConnectionState, problem: PhoneLink.Problem, phone: Boolean): SelfAutoState = when {
        link is ConnectionState.HandshakeComplete || link is ConnectionState.TransportStarted -> SelfAutoState.Connected
        phone && problem == PhoneLink.Problem.RETRYING -> SelfAutoState.Reconnecting
        phone && problem == PhoneLink.Problem.SERVER_OFF -> SelfAutoState.ServerOff
        phone && problem == PhoneLink.Problem.GAVE_UP -> SelfAutoState.Failed
        link is ConnectionState.Connecting || link is ConnectionState.Connected ||
            link is ConnectionState.StartingTransport -> SelfAutoState.Starting
        phone && problem == PhoneLink.Problem.STOPPED -> SelfAutoState.Disconnected
        link is ConnectionState.Disconnected && link.hadPhysicalConnection -> SelfAutoState.Disconnected
        else -> SelfAutoState.Off
    }

    /**
     * Whether the Android Auto screen has to wait until the rider picks it. Another phone on a cable or on Wi-Fi was
     * connected by hand, so that one comes up as before.
     */
    fun holdsScreenBack(loopback: Boolean) = onDashboard && loopback

    /** Android started the connection service again by itself, after the end of the process. */
    fun endsAfterRestart(mode: ConnectMode, carUnit: Boolean, connected: Boolean) =
        !connected && (mode == ConnectMode.PHONE || !carUnit)

    /**
     * Whether the connection service has nothing left to do. With another phone it goes on waiting for that phone, which
     * is what the rider chose there.
     */
    fun isIdle(link: ConnectionState, problem: PhoneLink.Problem, phone: Boolean) = phone && onDashboard &&
        problem != PhoneLink.Problem.RETRYING &&
        (link is ConnectionState.Disconnected || link is ConnectionState.Error)
}
