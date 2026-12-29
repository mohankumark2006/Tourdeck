package app.tourdeck.os

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * Where the user is and how to get elsewhere. A page knows its parent, so the way back is always the same, is never
 * longer than two steps and cannot run in circles. [openOutside] opens what the dashboard does not draw itself.
 */
@Stable
class DeckNavigator(
    start: Destination = Destination.Home,
    searching: Boolean = false,
    private val now: () -> Long = SystemClock::uptimeMillis,
    private val openOutside: (Destination) -> Boolean
) {
    var current by mutableStateOf(start)
        private set
    /** The search page lies over the map, on the dashboard as well as on the navigation page. */
    var searching by mutableStateOf(searching && start.hasMap)
        private set

    /** When the page last changed. */
    private var changedAt = Long.MIN_VALUE / 2
    /** When another screen was asked for, until the dashboard is in front again. */
    private var leftAt: Long? = null

    /** False when nothing was opened: another screen is already on its way, or this one is not there. */
    fun open(to: Destination): Boolean {
        val time = now()
        // A second quick tap must not open a second screen. After a while the first one is not coming any more.
        if (leftAt?.let { time - it < ON_ITS_WAY_MS } == true) return false
        if (!to.page) {
            if (!openOutside(to)) return false
            leftAt = time
            return true
        }
        searching = false
        if (to != current) {
            current = to
            changedAt = time
        }
        return true
    }

    fun search() {
        if (current.hasMap) searching = true
    }

    fun closeSearch() {
        if (searching) changedAt = now()
        searching = false
    }

    /** False when the user wants to leave the app. That takes a press of its own, not the rest of a quick double one. */
    fun back(): Boolean {
        if (searching) {
            closeSearch()
            return true
        }
        val parent = current.parent ?: return now() - changedAt < SETTLE_MS
        current = parent
        changedAt = now()
        return true
    }

    /** The dashboard is in front, also after another screen closed. */
    fun onShown() {
        if (leftAt != null) changedAt = now()
        leftAt = null
    }

    private val Destination.hasMap get() = this == Destination.Home || this == Destination.Navigation

    companion object {
        internal const val SETTLE_MS = 700L
        internal const val ON_ITS_WAY_MS = 2000L

        /** By name, because a later version may have other pages. */
        fun saver(openOutside: (Destination) -> Boolean): Saver<DeckNavigator, Any> = listSaver(
            save = { listOf(it.current.name, it.searching) },
            restore = { DeckNavigator(Destination.pageOf(it[0] as? String), it[1] == true, openOutside = openOutside) }
        )
    }
}
