package app.tourdeck.os

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.tourdeck.os.design.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The way into Self Auto says what Android Auto is doing, and never starts it by itself. */
class SelfAutoTileTest : DrawTest() {
    private val state = MutableStateFlow(SelfAutoState.Off)
    private val opened = mutableListOf<Destination>()

    @Before fun host() {
        TourDeckOs.host = object : OsHost {
            override fun trip() = TripNumbers(0f, 0, 0, 0.0)
            override fun resetTrip() = Unit
            override fun startDrive() = Unit
            override val selfAutoRunning = false
            override val selfAuto = state
            override fun onDashboardCreated(activity: Activity) = Unit
            override fun onDashboardResumed() = Unit
            override fun onDashboardStopped() = Unit
            override fun open(activity: Activity, to: Destination) = true
        }
    }

    private fun apps(name: String, w: Float, h: Float, scale: Float = 1f): Shown {
        val layout = DeckLayout.of(w, h)
        return show(name, (layout.page.width * 2).toInt(), (layout.page.height * 2).toInt()) {
            TextSize(scale) {
                DeckTheme(layout.unit) {
                    DeckTextScale(DeckType.MOST_ON_PAGES) {
                        AppsScreen(Modifier.fillMaxSize().background(Deck.Night)) { opened += it }
                    }
                }
            }
        }
    }

    @Test fun theTileFollowsAndroidAuto() {
        val shown = apps("self-auto-tile", 900f, 400f)
        SelfAutoState.entries.forEach {
            state.value = it
            shown.settle()
            assertTrue("$it", shown.texts().any { (text, _) -> text == it.said })
        }
        assertEquals("nothing opens by itself", emptyList<Destination>(), opened)
        shown.tap("Self Auto")
        assertEquals(listOf(Destination.SelfAuto), opened)
    }

    /** Both failures ask for the same thing, and the page behind the tile says which one it is. */
    @Test fun everyStateHasItsOwnWords() {
        assertEquals(SelfAutoState.entries.size - 1, SelfAutoState.entries.map { it.said }.toSet().size)
    }

    @Test fun theWordsFitWithLargeText() {
        listOf(568f to 320f, 640f to 360f, 915f to 412f).forEach { (w, h) ->
            val shown = apps("self-auto-tile-${w.toInt()}", w, h, 1.3f)
            SelfAutoState.entries.forEach {
                state.value = it
                shown.settle()
                val (_, result) = shown.texts().single { (text, _) -> text == it.said }
                assertFalse("$it is cut at $w x $h", cut(result))
            }
        }
    }
}
