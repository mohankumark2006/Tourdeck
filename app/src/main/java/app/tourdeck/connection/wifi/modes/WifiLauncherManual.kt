package app.tourdeck.connection.wifi.modes

import android.content.Context
import app.tourdeck.connection.wifi.WifiLauncher
import app.tourdeck.connection.wifi.WifiLauncherManager
import app.tourdeck.connection.wifi.WifiLauncherMode
import app.tourdeck.connection.wifi.WifiLauncherSharedServices
import app.tourdeck.connection.wifi.WifiLauncherStopSequence
import app.tourdeck.utils.Settings

class WifiLauncherManual(
    manager: WifiLauncherManager
) : WifiLauncher(manager) {

    override val mode = WifiLauncherMode.MANUAL

    override fun hasSameStartConfiguration(launcher: WifiLauncher) = launcher is WifiLauncherManual

    override fun hasWifiDirect() = false

    override fun hostsOwnAccessPoint() = false

    override fun hasWirelessServer() = false

    override fun hasLocalDiscovery() = false

    override fun start(noInfoToasts: Boolean) {
    }

    override fun stop(seq: WifiLauncherStopSequence) {
    }
}
