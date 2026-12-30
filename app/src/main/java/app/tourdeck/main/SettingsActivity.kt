package app.tourdeck.main

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.tourdeck.Routes
import app.tourdeck.os.BluetoothHub
import app.tourdeck.os.Destination
import app.tourdeck.os.SpeedUnit
import app.tourdeck.R
import app.tourdeck.TourScreen
import app.tourdeck.aap.AapService
import app.tourdeck.utils.Settings
import kotlinx.coroutines.launch

/** The few settings Android Auto needs on a phone. Each one is saved as soon as it is tapped. */
class SettingsActivity : TourScreen() {

    private class Choice(val label: String, val isChosen: () -> Boolean, val choose: () -> Unit)

    private val settings by lazy { Settings(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tourdeck_settings)
        findViewById<View>(R.id.td_back).setOnClickListener { finish() }
        findViewById<View>(R.id.td_open_aa).setOnClickListener { openAndroidAutoSettings() }
        findViewById<View>(R.id.td_about).setOnClickListener { Routes.open(this, Destination.About) }

        row(R.string.td_set_speed, *SpeedUnit.entries.map(::speedIn).toTypedArray())
        bluetoothRow()
        row(R.string.td_set_size,
            size(R.string.td_set_small, 80),
            size(R.string.td_set_normal, 100),
            size(R.string.td_set_large, 130))
        row(R.string.td_set_look,
            look(R.string.td_set_auto, Settings.NightMode.AUTO),
            look(R.string.td_set_day, Settings.NightMode.DAY),
            look(R.string.td_set_night, Settings.NightMode.NIGHT))
        row(R.string.td_set_quality,
            quality(getString(R.string.td_set_auto), Settings.Resolution.AUTO),
            quality("720p", Settings.Resolution._1280x720),
            quality("1080p", Settings.Resolution._1920x1080))
        row(R.string.td_set_smooth, smoothness(30), smoothness(60))
        row(R.string.td_set_driver, driver(R.string.td_set_left, false), driver(R.string.td_set_right, true))
    }

    private fun speedIn(unit: SpeedUnit) =
        Choice(unit.label, { SpeedUnit.current == unit }, { SpeedUnit.choose(this, unit) })

    private fun size(label: Int, percent: Int) =
        Choice(getString(label), { settings.textSizePercent == percent }, { settings.textSizePercent = percent })

    private fun look(label: Int, mode: Settings.NightMode) =
        Choice(getString(label), { settings.nightMode == mode }, { settings.nightMode = mode })

    private fun quality(label: String, resolution: Settings.Resolution) =
        Choice(label, { settings.resolutionId == resolution.id }, { settings.resolutionId = resolution.id; forgetSlowLink() })

    private fun smoothness(fps: Int) = Choice(getString(R.string.td_set_fps, fps),
        { settings.fpsLimit == fps }, { settings.fpsLimit = fps; forgetSlowLink() })

    private fun driver(label: Int, right: Boolean) =
        Choice(getString(label), { settings.rightHandDrive == right }, { settings.rightHandDrive = right })

    /** After a link that was too slow the picture is held down. A new choice is the way back. */
    private fun forgetSlowLink() {
        settings.videoProfileStarvationCapStored = false
        settings.videoProfileStarvationCapLinks = emptySet()
    }

    /** The state in one line. A tap leads to the details; the radio itself is switched in Android's own settings. */
    private fun bluetoothRow() {
        val details = {
            // Not left underneath: the next tap on Settings would lay a second one over it.
            if (Routes.open(this, Destination.Bluetooth)) finish()
        }
        val status = row(R.string.td_set_bluetooth,
            Choice(BluetoothHub.now.value.summary, { false }, details),
            Choice(getString(R.string.td_set_bluetooth_android), { false }, ::openBluetoothSettings)
        ).first()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { BluetoothHub.now.collect { status.text = it.summary } }
        }
    }

    private fun openBluetoothSettings() {
        for (page in listOf(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, android.provider.Settings.ACTION_SETTINGS)) try {
            return startActivity(Intent(page))
        } catch (_: ActivityNotFoundException) {
            // Not every phone has the first one.
        }
    }

    private fun row(title: Int, vararg choices: Choice): List<TextView> {
        val list = findViewById<ViewGroup>(R.id.td_settings_list)
        val row = LayoutInflater.from(this).inflate(R.layout.tourdeck_setting, list, false)
        row.findViewById<TextView>(R.id.td_setting_title).setText(title)
        val group = row.findViewById<LinearLayout>(R.id.td_setting_choices)
        val buttons = choices.map { choice ->
            (LayoutInflater.from(this).inflate(R.layout.tourdeck_choice, group, false) as TextView).also {
                it.text = choice.label
                group.addView(it)
            }
        }
        fun refresh() = buttons.forEachIndexed { i, button -> button.isSelected = choices[i].isChosen() }
        buttons.forEachIndexed { i, button -> button.setOnClickListener { choices[i].choose(); refresh() } }
        refresh()
        list.addView(row)
        return buttons
    }

    // Nothing connects by itself or takes the screen while this page is open.
    override fun onStart() {
        super.onStart()
        BluetoothHub.start(this)
        isVisible = true
        AapService.instance?.onSettingsScreenVisibility(visible = true)
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        AapService.instance?.onSettingsScreenChanged(inForeground = true)
    }

    override fun onPause() {
        super.onPause()
        isForeground = false
        AapService.instance?.onSettingsScreenChanged(inForeground = false)
    }

    override fun onStop() {
        super.onStop()
        BluetoothHub.stop(this)
        isVisible = false
        AapService.instance?.onSettingsScreenVisibility(visible = false)
    }

    companion object {
        @Volatile var isForeground = false
            private set
        @Volatile var isVisible = false
            private set
    }
}
