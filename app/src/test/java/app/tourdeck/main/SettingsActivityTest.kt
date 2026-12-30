package app.tourdeck.main

import android.content.Context
import android.os.Looper
import app.tourdeck.SelfAutoChoices
import app.tourdeck.Routes
import app.tourdeck.SelfAuto
import app.tourdeck.os.BluetoothHub
import app.tourdeck.os.BluetoothState
import app.tourdeck.os.DashboardActivity
import app.tourdeck.os.DeckSettings
import app.tourdeck.os.Destination
import app.tourdeck.utils.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The rows themselves are tested where they are drawn, in SettingsScreenTest of the dashboard. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [33])
class SettingsActivityTest {
    private val app: Context = RuntimeEnvironment.getApplication()

    /** The receiver neither raises its screen nor connects while these are true. */
    @Test fun `the receiver knows when the page is open`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(SettingsActivity.isVisible && SettingsActivity.isForeground)
        assertNull("opening it asks for nothing", shadowOf(controller.get()).nextStartedActivity)
        controller.pause()
        assertTrue(SettingsActivity.isVisible && !SettingsActivity.isForeground)
        controller.stop()
        assertFalse(SettingsActivity.isVisible)
        controller.destroy()
        assertEquals("nobody listens any more", BluetoothState.Unknown, BluetoothHub.now.value.state)
    }

    @Test fun `each choice for Android Auto is kept by the receiver`() {
        val choices = SelfAutoChoices.of(app)
        assertEquals("today's values are the start", listOf(1, 0, 0, 1, 0), choices.map { it.chosen })
        choices.forEach { choice ->
            for (i in choice.options.indices) {
                choice.choose(i)
                assertEquals(choice.title, i, choice.chosen)
            }
        }
        val saved = Settings(app)
        assertEquals(130, saved.textSizePercent)
        assertEquals(Settings.NightMode.NIGHT, saved.nightMode)
        assertEquals(Settings.Resolution._1920x1080.id, saved.resolutionId)
        assertEquals(60, saved.fpsLimit)
        assertTrue(saved.rightHandDrive)
        assertEquals("read again by the next page", choices.map { it.chosen }, SelfAutoChoices.of(app).map { it.chosen })
        choices.forEach { it.reset() }
        assertEquals(listOf(1, 0, 0, 1, 0), SelfAutoChoices.of(app).map { it.chosen })
    }

    @Test fun `a new picture quality ends the brake of a slow link`() {
        val settings = Settings(app)
        settings.videoProfileStarvationCapStored = true
        SelfAutoChoices.of(app)[2].choose(1)
        assertFalse(Settings(app).videoProfileStarvationCapStored)
    }

    @Test fun `a value that is not offered marks nothing and is left alone`() {
        Settings(app).fpsLimit = 45
        val smooth = SelfAutoChoices.of(app)[3]
        assertEquals(-1, smooth.chosen)
        assertEquals(45, Settings(app).fpsLimit)
        smooth.choose(0)
        assertEquals(30, Settings(app).fpsLimit)
    }

    @Test fun `without reconnecting a lost session waits for the rider`() {
        SelfAuto.onPicked()
        assertFalse(SelfAuto.waitsForRider)
        DeckSettings.reconnect.choose(app, false)
        assertTrue(SelfAuto.waitsForRider)
        DeckSettings.reset(app)
        assertFalse(SelfAuto.waitsForRider)
    }

    @Test fun `the dashboard opens with the page that was asked for`() {
        for (page in listOf(Destination.Bluetooth, Destination.Weather)) {
            val intent = Routes.intent(app, page)
            assertEquals(DashboardActivity::class.java.name, intent.component!!.className)
            assertTrue("$page", intent.extras!!.keySet().any { intent.getStringExtra(it) == page.name })
        }
    }
}
