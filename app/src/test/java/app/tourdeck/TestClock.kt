package app.tourdeck

import java.time.Duration

/** Every test starts with the clock at 0, but the dashboard remembers the test before. Real time never goes back. */
object TestClock {
    private var hours = 0L
    fun later(): Duration = Duration.ofHours(++hours * 12)
}
