package app.tourdeck.main

import android.os.Bundle
import app.tourdeck.BuildConfig
import app.tourdeck.Routes
import app.tourdeck.SelfAutoChoices
import app.tourdeck.TourScreen
import app.tourdeck.aap.AapService
import app.tourdeck.os.BluetoothHub
import app.tourdeck.os.Destination
import app.tourdeck.os.SettingsHost
import app.tourdeck.os.showSettings

/** The settings page. The receiver has to know that it is open, so it is a screen of its own and not a dashboard page. */
class SettingsActivity : TourScreen() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showSettings(this, SettingsHost(BuildConfig.VERSION_NAME, SelfAutoChoices.of(this), ::openPage, { openAndroidAutoSettings() }, ::finish))
    }

    private fun openPage(to: Destination) {
        // A page of the dashboard: not left underneath, or the next tap on Settings would lay a second one over it.
        if (Routes.open(this, to) && to.page) finish()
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
