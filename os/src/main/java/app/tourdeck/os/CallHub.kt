package app.tourdeck.os

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The only place in the dashboard that knows calls. It acts only when the rider taps, and then through Android's own
 * call functions. It is not the phone app: it neither rings nor chooses where the sound goes, and it never touches the
 * music. Android and the music app settle that among themselves.
 *
 * It works while the dashboard is on screen. Afterwards everything is forgotten, so no old call can greet the rider.
 */
object CallHub {
    private val state = MutableStateFlow(CallNow())
    val now: StateFlow<CallNow> = state.asStateFlow()

    internal var lineOf: (Context) -> CallLine = ::AndroidCalls
    internal var working: CoroutineDispatcher = Dispatchers.IO

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var line: CallLine? = null
    private var listening = false
    /** The screen this runs for. A new one can start before the old one stops. */
    private var owner: Any? = null

    /** What Android said last. It often says the same thing twice. */
    private var last: LineState? = null
    /** A number that came before the news that it rings. Android sends the two separately. */
    private var early: Early? = null
    private var naming: Job? = null
    private var waiting: Job? = null
    private var fading: Job? = null

    private class Early(val number: String?, val at: Long)

    fun start(from: Context) {
        owner = from
        if (line == null) line = lineOf(from.applicationContext)
        check()
    }

    fun stop(from: Context) {
        if (owner !== from) return
        owner = null
        forget()
        line = null
        state.value = CallNow()
    }

    private fun forget() {
        if (listening) line?.letGo()
        listening = false
        listOf(naming, waiting, fading).forEach { it?.cancel() }
        last = null
        early = null
    }

    /** Looks at the permissions again, for example after an answer about them. */
    fun check() {
        val line = line ?: return
        if (!line.exists || !line.allowed) {
            forget()
            state.value = CallNow(if (line.exists) CallState.NotAllowed else CallState.Unavailable)
            return
        }
        if (!listening) {
            state.value = able(CallNow())
            listening = true
            if (!line.listen(::hear, ::number)) {
                forget()
                state.value = CallNow(CallState.NotAllowed)
            }
        } else state.value = able(state.value)
    }

    private fun able(now: CallNow): CallNow {
        val line = line ?: return now
        return now.copy(
            tellsCaller = line.tellsCaller,
            canAnswer = line.canAnswer,
            // Android has one function for refusing and for hanging up. With two calls it may end the one that is on.
            canReject = line.canEnd && !now.second,
            canEnd = line.canEnd
        )
    }

    private fun hear(new: LineState) {
        val before = last
        if (new == before || !listening) return
        last = new
        val old = state.value
        listOf(naming, waiting, fading).forEach { it?.cancel() }
        when (new) {
            LineState.Ringing -> {
                val second = before == LineState.OffHook || line?.talking == true
                state.value = able(CallNow(CallState.Incoming, second = second))
                early?.takeIf { SystemClock.elapsedRealtime() - it.at < EARLY_MS }?.let { show(it.number) }
            }
            LineState.OffHook -> state.value = able(
                CallNow(
                    if (before == LineState.Idle) CallState.Outgoing else CallState.Active,
                    when {
                        before != LineState.Ringing -> null
                        !old.second || old.asked == CallWish.Answer -> old.caller
                        // Which of the two calls goes on is not known, so no name is shown.
                        else -> null
                    }
                )
            )
            LineState.Idle -> {
                val end = when (before) {
                    null -> CallState.Idle
                    LineState.Ringing -> if (old.asked == CallWish.Reject) CallState.Rejected else CallState.NotAnswered
                    else -> CallState.Ended
                }
                state.value = able(CallNow(end, old.caller.takeIf { end != CallState.Idle }))
                if (end != CallState.Idle) fading = scope.launch {
                    delay(SHOWN_MS)
                    state.value = able(CallNow(CallState.Idle))
                }
            }
        }
        early = null
    }

    private fun number(number: String?) {
        if (!listening) return
        if (last == LineState.Ringing) show(number) else early = Early(number, SystemClock.elapsedRealtime())
    }

    private fun show(number: String?) {
        val clean = number?.trim()?.ifEmpty { null }
        // Told twice: the name is known or on its way.
        if (clean != null && clean == state.value.caller?.number) return
        naming?.cancel()
        state.value = state.value.copy(caller = clean?.let { Caller(it) }, hidden = clean == null)
        val line = line ?: return
        if (clean == null) return
        naming = scope.launch {
            val name = withContext(working) { line.nameOf(clean) } ?: return@launch
            if (state.value.caller?.number == clean) state.value = state.value.copy(caller = Caller(clean, name))
        }
    }

    fun answer() { if (now.value.ringing && now.value.canAnswer) ask(CallWish.Answer) { it.answer() } }

    fun reject() { if (now.value.ringing && now.value.canReject) ask(CallWish.Reject) { it.end() } }

    fun end() { if (now.value.talking && now.value.canEnd) ask(CallWish.End) { it.end() } }

    /** Asks once and then waits for what the phone really does. The screen never runs ahead of it. */
    private fun ask(wish: CallWish, act: (CallLine) -> Boolean) {
        val line = line ?: return
        if (state.value.asked != null) return
        state.value = state.value.copy(asked = wish, stuck = false)
        waiting = scope.launch {
            val taken = withContext(working) { act(line) }
            if (taken) delay(PATIENCE_MS)
            // Any news from the phone ends this wait.
            state.value = able(state.value.copy(asked = null, stuck = true))
        }
    }

    fun showPhone() { line?.showPhone() }

    private const val EARLY_MS = 2_000L
    /** How long the end of a call stays on screen. */
    internal const val SHOWN_MS = 4_000L
    internal const val PATIENCE_MS = 4_000L
}
