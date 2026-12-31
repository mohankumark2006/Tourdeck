package app.tourdeck.os

import android.location.Location
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tourdeck.os.design.DeckText
import app.tourdeck.os.design.DeckType
import kotlinx.coroutines.flow.filterNotNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** A map under another page must not cost what a map in view costs, and must be right again at once. */
class CoveredMapTest : DrawTest() {
    private var lat = 12.0
    private var covered by mutableStateOf(false)
    /** Every place the map was told, in order. */
    private val told = mutableListOf<Double>()

    @Before fun start() {
        FakeMaps.host()
        Drive.forget()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    @After fun end() = Drive.forget()

    /** About 40 km/h. */
    private fun hear() {
        lat += 0.0001
        TourDeckOs.onFix(Location("gps").apply {
            latitude = lat; longitude = 77.59; accuracy = 5f; speed = 11f
            elapsedRealtimeNanos = SystemClock.elapsedRealtime() * 1_000_000
        })
    }

    private fun map() = show("covered-map", 300, 200) {
        placeForMap(covered).value?.latitude?.let { if (told.lastOrNull() != it) told += it }
    }

    /** Two halves of a second, so that the fixes are a second apart. */
    private fun ride(screen: Shown, seconds: Int) = repeat(seconds) {
        hear()
        screen.settle()
        screen.settle()
    }

    @Test fun inViewItGetsEveryFix() {
        val screen = map()
        ride(screen, 10)
        assertEquals(10, told.size)
        assertEquals(lat, told.last(), 0.0)
    }

    @Test fun coveredItMovesOnNowAndThenAndIsRightAtOnceWhenItIsBack() {
        val screen = map()
        ride(screen, 2)
        covered = true
        screen.settle()
        told.clear()
        ride(screen, 30)
        assertTrue("${told.size} moves in 30 s", told.size in 2..4)
        assertTrue("never far behind: ${lat - told.last()}", lat - told.last() <= 0.00115)
        covered = false
        screen.settle()
        assertEquals("the newest place, without a new fix", lat, told.last(), 0.0)
        told.clear()
        ride(screen, 5)
        assertEquals(5, told.size)
    }

    /** The camera gets every place, but the panel with its corners, buttons and notes is not composed again for it. */
    @Test fun aNewPlaceDoesNotComposeThePanelAgain() {
        var composed = 0
        val seen = mutableListOf<Double>()
        val screen = show("quiet-map", 300, 200) {
            composed++
            val here = placeForMap(covered)
            val known by remember { derivedStateOf { here.value != null } }
            LaunchedEffect(Unit) { snapshotFlow { here.value }.filterNotNull().collect { seen += it.latitude } }
            if (known) DeckText("Known", DeckType.Body)
        }
        ride(screen, 1)
        val before = composed
        seen.clear()
        ride(screen, 10)
        assertEquals(10, seen.size)
        assertEquals("composed again", 0, composed - before)
    }
}
