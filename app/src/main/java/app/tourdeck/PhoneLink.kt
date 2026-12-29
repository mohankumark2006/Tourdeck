package app.tourdeck

import kotlinx.coroutines.flow.MutableStateFlow

/** What running Android Auto on this phone's own screen is waiting for, for the home screen to show. */
object PhoneLink {
    enum class Problem { NONE, SERVER_OFF, RETRYING, GAVE_UP }

    val problem = MutableStateFlow(Problem.NONE)

    private const val MAX_RETRIES = 4
    private const val RETRY_DELAY_MS = 3_000L
    private var retries = 0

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
        problem.value = Problem.NONE
    }

    fun onStartedByUser() = onConnected()

    fun onServerOff() {
        problem.value = Problem.SERVER_OFF
    }
}
