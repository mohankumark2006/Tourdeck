package app.tourdeck.os

import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A closed dashboard must not stay in memory: with it stays its whole map. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33, 36])
class ScreensLetGoTest {
    /** Notes which services of Android were taken from the screen instead of from the app. */
    class Screen : Activity() {
        val asked = mutableListOf<String>()
        override fun getSystemService(name: String): Any? = super.getSystemService(name).also { asked += name }
    }

    @After fun end() = MediaHub.forget()

    /** The manager of a screen keeps it for ever: Android holds the listener, that holds the manager's screen. */
    @Test fun theMusicListenerIsOneOfTheAppAndNotOfTheScreen() {
        repeat(3) {
            val screen = Robolectric.buildActivity(Screen::class.java).setup()
            MediaHub.start(screen.get())
            MediaHub.accessChanged()
            MediaHub.stop(screen.get())
            assertFalse(Context.MEDIA_SESSION_SERVICE in screen.get().asked)
            screen.pause().stop().destroy()
        }
    }

    @Test fun aNewDashboardTakesOverBeforeTheOldOneStops() {
        val old = Robolectric.buildActivity(Screen::class.java).setup().get()
        val new = Robolectric.buildActivity(Screen::class.java).setup().get()
        MediaHub.start(old)
        MediaHub.start(new)
        MediaHub.stop(old)
        // Still served: the change is asked for with the new one, and nothing of the old is needed.
        old.asked.clear()
        MediaHub.accessChanged()
        assertEquals(emptyList<String>(), old.asked)
        MediaHub.stop(new)
    }

    @Suppress("DEPRECATION")
    @Test fun theMapForgetsOnlyWhenThePhoneIsShortOfMemory() {
        listOf(
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW, ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND, ComponentCallbacks2.TRIM_MEMORY_MODERATE, ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ).forEach { assertTrue("$it", isTight(it)) }
        assertFalse(isTight(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertFalse("only hidden", isTight(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
    }
}
