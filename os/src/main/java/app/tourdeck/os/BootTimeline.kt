package app.tourdeck.os

/** Real startup work. The loading line moves only when one of these is done. */
enum class BootStep { DashboardDrawn, MapReady, Settled }

/** When each part of the boot screen shows, and when it may leave. All times in milliseconds. */
class BootTimeline(private val still: Boolean = false) {
    private val done = mutableSetOf<BootStep>()
    private var waited = 0L
    private var calm = false

    /** Time in the animation. A stalled frame moves it only a little, so nothing is skipped. */
    var time = if (still) PLAY_MS else 0L
        private set

    /** The loading line, 0 to 1. Never ahead of the work that is really done. */
    var line = 0f
        private set

    /** Time to show the dashboard: everything is ready, or it takes too long to keep the driver waiting. */
    val finished
        get() = waited >= LIMIT_MS || (line >= 1f && time >= PLAY_MS && (!still || waited >= STILL_MS))

    fun done(step: BootStep) { done += step }

    fun advance(ms: Long) {
        waited += ms
        val step = ms.coerceAtMost(LONGEST_FRAME_MS)
        val real = done.size / BootStep.entries.size.toFloat()
        if (still) {
            line = real
            return
        }
        // Building the dashboard makes the first frames stall. Black hides that; a moving light would not.
        calm = calm || ms <= CALM_FRAME_MS || waited >= CALM_LIMIT_MS
        if (!calm) return
        time += step
        if (time > LINE_START_MS) line = (line + step / LINE_MS).coerceAtMost(real).coerceAtLeast(line)
    }

    /** 0 to 1 over [length] from [start], slowing down at the end. */
    fun part(start: Long, length: Long): Float {
        val left = 1 - ((time - start) / length.toFloat()).coerceIn(0f, 1f)
        return 1 - left * left * left
    }

    companion object {
        const val PLAY_MS = 1000L
        const val LIMIT_MS = 3000L
        const val STILL_MS = 600L
        const val LINE_START_MS = 300L
        private const val LINE_MS = 600f
        private const val LONGEST_FRAME_MS = 50L
        private const val CALM_FRAME_MS = 34L
        private const val CALM_LIMIT_MS = 500L
    }
}
