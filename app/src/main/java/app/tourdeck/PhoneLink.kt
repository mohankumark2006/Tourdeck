package app.tourdeck

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow

/** What running Android Auto on this phone's own screen is waiting for, for the home screen to show. */
object PhoneLink {
    enum class Problem { NONE, SERVER_OFF, RETRYING, GAVE_UP, STOPPED }

    val problem = MutableStateFlow(Problem.NONE)

    private const val MAX_RETRIES = 4
    private const val RETRY_DELAY_MS = 3_000L
    private var retries = 0

    /** About 40 seconds. Android starts a crashed Android Auto again within 10; the rest is for a slow phone. */
    private const val MAX_REFUSED = 12
    private var refused = 0

    /** Android Auto's server can be down this long after a lost session, so a refusal then is not the last word. */
    private const val SERVER_BACK_MS = 60_000L
    private var lostAt: Long? = null

    /**
     * How long to wait before dialling again, or null when it is time to stop.
     *
     * Android Auto keeps a session that was cut off for about 10 seconds and answers nobody until
     * it lets go of it, so a single attempt after a crash or a swipe-away always fails.
     */
    fun nextRetryDelayMs(): Long? {
        if (retries >= MAX_RETRIES) {
            problem.value = Problem.GAVE_UP
            return null
        }
        retries++
        problem.value = Problem.RETRYING
        return RETRY_DELAY_MS
    }

    fun onConnected() {
        retries = 0
        refused = 0
        problem.value = Problem.NONE
    }

    fun onStartedByUser() = onConnected()

    /** A session ended by itself while the rider was on the dashboard. Nobody dials until Self Auto is picked again. */
    fun onLostUnseen(now: Long = SystemClock.elapsedRealtime()) {
        onConnected()
        lostAt = now
        problem.value = Problem.STOPPED
    }

    /** The rider picks Self Auto. Shortly after a lost session the dials go on while the server is down, as they do there. */
    fun onPicked(now: Long = SystemClock.elapsedRealtime()) {
        val justLost = lostAt?.let { now - it in 0..SERVER_BACK_MS } == true
        lostAt = null
        onStartedByUser()
        if (justLost) nextRetryDelayMs()
    }

    /**
     * Nobody listened. After a lost session that is normal for a while, because Android Auto's server went
     * down with it, so the retries go on. Without a session before it, the user has to turn the server on.
     */
    fun onServerOff() {
        if (isRetrying && refused < MAX_REFUSED) refused++ else problem.value = Problem.SERVER_OFF
    }

    /**
     * Whoever was dialling is gone: the user called it off, or the service ended. Without this the page would say
     * "Reconnecting" for ever, and picking Self Auto again would wait for a dial that never comes.
     */
    fun onRetriesCalledOff(now: Long = SystemClock.elapsedRealtime()) {
        if (isRetrying) onLostUnseen(now)
    }

    /** The receiver ended the session itself and will not dial again. */
    fun onGivenUp() { problem.value = Problem.GAVE_UP }

    /** Nobody dials any more, and no session is coming. */
    val isOver get() = problem.value.let { it == Problem.SERVER_OFF || it == Problem.GAVE_UP || it == Problem.STOPPED }

    val isRetrying get() = problem.value == Problem.RETRYING

    /** How long to wait after a refused dial, or null when nobody is waiting for a session to come back. */
    fun delayAfterRefusalMs(): Long? = if (isRetrying) RETRY_DELAY_MS else null
}
