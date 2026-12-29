package app.tourdeck

import kotlinx.coroutines.flow.MutableStateFlow

/** What running Android Auto on this phone's own screen is waiting for, for the home screen to show. */
object PhoneLink {
    enum class Problem { NONE, SERVER_OFF, RETRYING, GAVE_UP }

    val problem = MutableStateFlow(Problem.NONE)

    private const val MAX_RETRIES = 4
    private const val RETRY_DELAY_MS = 3_000L
    private var retries = 0

    /** About 40 seconds. Android starts a crashed Android Auto again within 10; the rest is for a slow phone. */
    private const val MAX_REFUSED = 12
    private var refused = 0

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

    /**
     * Nobody listened. After a lost session that is normal for a while, because Android Auto's server went
     * down with it, so the retries go on. Without a session before it, the user has to turn the server on.
     */
    fun onServerOff() {
        if (isRetrying && refused < MAX_REFUSED) refused++ else problem.value = Problem.SERVER_OFF
    }

    val isRetrying get() = problem.value == Problem.RETRYING

    /** How long to wait after a refused dial, or null when nobody is waiting for a session to come back. */
    fun delayAfterRefusalMs(): Long? = if (isRetrying) RETRY_DELAY_MS else null
}
