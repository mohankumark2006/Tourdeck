package app.tourdeck.connection.wifi.modes

import app.tourdeck.connection.ConnectionStage
import app.tourdeck.connection.ConnectionStageTracker
import app.tourdeck.connection.wifi.WifiLauncher
import app.tourdeck.connection.wifi.WifiLauncherManager
import app.tourdeck.connection.wifi.WifiLauncherMode
import app.tourdeck.connection.wifi.WifiLauncherStopSequence

class WifiLauncherAuto(
    manager: WifiLauncherManager
) : WifiLauncher(manager) {

    override val mode = WifiLauncherMode.AUTO

    override fun hasSameStartConfiguration(launcher: WifiLauncher): Boolean {
        return launcher is WifiLauncherAuto
    }

    override fun hasWifiDirect() = false

    override fun hostsOwnAccessPoint() = false

    override fun hasWirelessServer() = true

    override fun hasLocalDiscovery() = true

    override fun start(noInfoToasts: Boolean) {
        // Auto discovery for standard server mode via NSD/mDNS
        // #startDiscovery(oneShot = false) handled by SharedServices
        ConnectionStageTracker.report(ConnectionStage.SEARCHING)
    }

    override fun stop(seq: WifiLauncherStopSequence) {
    }
}
