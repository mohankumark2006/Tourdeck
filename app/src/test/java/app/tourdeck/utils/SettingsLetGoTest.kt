package app.tourdeck.utils

import android.app.Activity
import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Modifier

/** HeadUnitScreenConfig keeps the settings of the last Self Auto screen for as long as the app lives. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 33, 36])
class SettingsLetGoTest {
    @Test fun theyHoldTheAppAndNotTheScreen() {
        val screen = Robolectric.buildActivity(Activity::class.java).setup().get()
        val settings = Settings(screen)
        val held = Settings::class.java.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }.map { it.get(settings) }
        assertNull(held.firstOrNull { it === screen })
        assertEquals(1, held.count { it === RuntimeEnvironment.getApplication() })
    }

    @Test fun aScreenAndTheAppReadTheSameValues() {
        val screen = Robolectric.buildActivity(Activity::class.java).setup().get()
        Settings(screen).resolutionId = 3
        assertEquals(3, Settings(RuntimeEnvironment.getApplication()).resolutionId)
        Settings(RuntimeEnvironment.getApplication()).resolutionId = 1
        assertEquals(1, Settings(screen).resolutionId)
    }
}
