package app.tourdeck.main

import android.os.Looper
import android.view.ViewGroup
import android.widget.TextView
import app.tourdeck.R
import app.tourdeck.os.BluetoothHub
import app.tourdeck.os.BluetoothState
import app.tourdeck.os.DashboardActivity
import app.tourdeck.os.Destination
import app.tourdeck.os.SpeedUnit
import app.tourdeck.utils.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [33])
class SettingsActivityTest {

    private fun SettingsActivity.choices(row: Int): List<TextView> {
        val list = findViewById<ViewGroup>(R.id.td_settings_list)
        val group = list.getChildAt(row).findViewById<ViewGroup>(R.id.td_setting_choices)
        return (0 until group.childCount).map { group.getChildAt(it) as TextView }
    }

    @Test fun `each row shows one choice and a tap saves it`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val screen = controller.get()
        assertTrue(SettingsActivity.isVisible)
        assertEquals(7, screen.findViewById<ViewGroup>(R.id.td_settings_list).childCount)
        // The Bluetooth row chooses nothing; it has a test of its own.
        for (row in (0 until 7) - BLUETOOTH) for (i in screen.choices(row).indices) {
            screen.choices(row)[i].performClick()
            assertEquals("row $row", listOf(i), screen.choices(row).indices.filter { screen.choices(row)[it].isSelected })
        }
        assertEquals(SpeedUnit.Mph, SpeedUnit.current)
        SpeedUnit.choose(screen, SpeedUnit.Kmh)
        val saved = Settings(screen)
        assertEquals(130, saved.textSizePercent)
        assertEquals(Settings.NightMode.NIGHT, saved.nightMode)
        assertEquals(Settings.Resolution._1920x1080.id, saved.resolutionId)
        assertEquals(60, saved.fpsLimit)
        assertTrue(saved.rightHandDrive)
        controller.pause().stop().destroy()
        assertFalse(SettingsActivity.isVisible)
    }

    @Test fun `the Bluetooth row says the state and leads to the details and to Android`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val screen = controller.get()
        shadowOf(Looper.getMainLooper()).idle()
        val (state, settings) = screen.choices(BLUETOOTH)
        assertEquals(BluetoothHub.now.value.summary, state.text)
        settings.performClick()
        assertEquals(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, shadowOf(screen).nextStartedActivity.action)
        assertFalse(screen.isFinishing)
        state.performClick()
        val opened = shadowOf(screen).nextStartedActivity
        assertEquals(DashboardActivity::class.java.name, opened.component!!.className)
        assertTrue("with the page by name", opened.extras!!.keySet().any { opened.getStringExtra(it) == Destination.Bluetooth.name })
        assertTrue("not left underneath", screen.isFinishing)
        controller.pause().stop().destroy()
        assertEquals("nobody listens any more", BluetoothState.Unknown, BluetoothHub.now.value.state)
    }

    private companion object {
        const val BLUETOOTH = 1
    }
}
