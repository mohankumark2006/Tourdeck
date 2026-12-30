package app.tourdeck.os

/** What Android's phone part says, and no more: it has only these three. */
internal enum class LineState { Idle, Ringing, OffHook }

enum class CallState {
    /** No phone in this device. */
    Unavailable,
    /** The rider has not switched calls on, or Android took the permission back. */
    NotAllowed,
    /** Android has not answered yet. */
    Unknown,
    Idle,
    Incoming,
    /** From dialling to the end. Android does not tell other apps when the other side picks up. */
    Outgoing,
    Active,
    Ended,
    /** Refused with the button of TOUR DECK. */
    Rejected,
    /** It rang and stopped: missed, or refused or answered somewhere else. Android does not say which. */
    NotAnswered
}

/** Which button was tapped and waits for Android. */
enum class CallWish { Answer, Reject, End }

/** Only what Android told. Lives in memory while the call lasts and never appears in a log. */
class Caller(val number: String, val name: String? = null) {
    val title get() = name ?: number
    override fun equals(other: Any?) = other is Caller && other.number == number && other.name == name
    override fun hashCode() = number.hashCode() * 31 + name.hashCode()
    override fun toString() = "Caller"
}

/** Everything known about calls at this moment. */
data class CallNow(
    val state: CallState = CallState.Unknown,
    val caller: Caller? = null,
    /** Android may tell who is calling. */
    val tellsCaller: Boolean = false,
    /** Android said that this caller hides the number. Without this, a missing [caller] says nothing about the caller. */
    val hidden: Boolean = false,
    /** It rings while another call is on. */
    val second: Boolean = false,
    val canAnswer: Boolean = false,
    val canReject: Boolean = false,
    val canEnd: Boolean = false,
    val asked: CallWish? = null,
    /** Android was asked and nothing happened. */
    val stuck: Boolean = false
) {
    val ringing get() = state == CallState.Incoming
    /** A call is on, or has just ended. */
    val ongoing get() = state in setOf(
        CallState.Outgoing, CallState.Active, CallState.Ended, CallState.Rejected, CallState.NotAnswered
    )
    val talking get() = state == CallState.Outgoing || state == CallState.Active

    val summary
        get() = when (state) {
            CallState.Unavailable -> "This phone has no calls"
            CallState.NotAllowed -> "Calls are not shown"
            CallState.Unknown -> "Call state not known"
            CallState.Idle -> "No call"
            CallState.Incoming -> if (second) "Second call" else "Incoming call"
            CallState.Outgoing -> "Outgoing call"
            CallState.Active -> "On a call"
            CallState.Ended -> "Call ended"
            CallState.Rejected -> "Call rejected"
            CallState.NotAnswered -> "Not answered here"
        }

    /** Never a guess: a name, a number, or that it is not known. */
    val who get() = caller?.title ?: if (hidden) "Unknown caller" else "Caller not shown"
}

/** The phone behind a small interface, so that tests can bring a made-up one. */
internal interface CallLine {
    val exists: Boolean
    /** May see whether there is a call. */
    val allowed: Boolean
    val tellsCaller: Boolean
    /** This Android and this permission have a way to do it. The phone can still refuse. */
    val canAnswer: Boolean
    val canEnd: Boolean
    /** Someone is talking right now, on whatever app. */
    val talking: Boolean

    /**
     * Reports on the main thread, first the state of now. [onNumber] gets null for a caller who hides the number. False
     * when Android refuses.
     */
    fun listen(onState: (LineState) -> Unit, onNumber: (String?) -> Unit): Boolean
    /** Reads the contacts, so never on the main thread. */
    fun nameOf(number: String): String?
    /** False when Android refuses at once. */
    fun answer(): Boolean
    fun end(): Boolean
    /** Brings the phone's own call screen to the front. */
    fun showPhone()
    fun letGo()
}
