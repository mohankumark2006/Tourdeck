package app.tourdeck

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.tourdeck.App
import app.tourdeck.aap.AapService
import app.tourdeck.connection.wifi.WifiLauncherMode
import app.tourdeck.main.OnboardingActivity
import app.tourdeck.utils.Settings
import app.tourdeck.utils.Settings.ConnectionMode

/** Where Android Auto comes from. Only the chosen one runs, so the others cost nothing. */
enum class ConnectMode {
    PHONE, USB, WIRELESS;

    fun apply(context: Context) {
        prefs(context).edit().putString("mode", name).apply()
        val settings = App.provide(context).settings
        settings.connectionModes = when (this) {
            PHONE -> setOf(ConnectionMode.SELF)
            USB -> setOf(ConnectionMode.USB)
            WIRELESS -> setOf(ConnectionMode.WIFI)
        }
        settings.listenForUsbDevices = this == USB
        settings.wifiConnectionMode = if (this == WIRELESS) WifiLauncherMode.NATIVE else WifiLauncherMode.MANUAL
        // A service already running still holds what the last mode started.
        if (AapService.instance != null) {
            ContextCompat.startForegroundService(context, Intent(context, AapService::class.java).setAction(
                if (this == WIRELESS) AapService.ACTION_START_WIRELESS else AapService.ACTION_STOP_WIRELESS
            ))
        }
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("tourdeck", Context.MODE_PRIVATE)

        fun current(context: Context): ConnectMode =
            values().firstOrNull { it.name == prefs(context).getString("mode", null) } ?: PHONE

        /** Settings Tourdeck always runs with, whatever an earlier version stored. */
        fun prepare(context: Context) {
            val settings = App.provide(context).settings
            settings.onboardingVersion = OnboardingActivity.CURRENT_ONBOARDING_VERSION
            settings.projectionPlatform = Settings.ProjectionPlatform.ANDROID_AUTO
            settings.screenOrientation = Settings.ScreenOrientation.LANDSCAPE
            // Square pixels whatever the width, so hiding the panel mid-drive cannot stretch the map.
            settings.videoFitMode = Settings.VideoFitMode.COVER
            TourPanel.reserveSpace(context, settings)
            if (!prefs(context).contains("mode")) PHONE.apply(context)
        }
    }
}
