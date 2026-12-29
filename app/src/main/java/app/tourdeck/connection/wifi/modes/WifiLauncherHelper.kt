package app.tourdeck.connection.wifi.modes

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.widget.Toast
import app.tourdeck.App
import app.tourdeck.R
import app.tourdeck.connection.ConnectionStage
import app.tourdeck.connection.ConnectionStageTracker
import app.tourdeck.connection.wifi.modes.helper.NearbyManager
import app.tourdeck.connection.wifi.modes.helper.HelperStrategy
import app.tourdeck.connection.wifi.WifiLauncher
import app.tourdeck.connection.wifi.WifiLauncherManager
import app.tourdeck.connection.wifi.WifiLauncherMode
import app.tourdeck.connection.wifi.WifiLauncherStopSequence
import app.tourdeck.utils.AppLog
import app.tourdeck.utils.HotspotManager
import app.tourdeck.utils.Settings
import app.tourdeck.utils.ToastUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WifiLauncherHelper : WifiLauncher {

    val strategy: HelperStrategy

    var nearbyManager: NearbyManager? = null
        private set

    constructor(manager: WifiLauncherManager) : super(manager) {
        // copy settings early in construction to align with #hasSameStartConfiguration
        this.strategy = settings.helperConnectionStrategy
    }

    constructor(manager: WifiLauncherManager, strategy: HelperStrategy) : super(manager) {
        this.strategy = strategy
    }


    override val mode = WifiLauncherMode.HELPER

    override fun hasSameStartConfiguration(launcher: WifiLauncher): Boolean {
        return launcher is WifiLauncherHelper && launcher.strategy == strategy
    }

    override fun hasWifiDirect() = strategy == HelperStrategy.WIFI_DIRECT

    override fun hostsOwnAccessPoint() = strategy == HelperStrategy.HEADUNIT_HOTSPOT

    override fun hasWirelessServer() = true

    override fun hasLocalDiscovery(): Boolean {
        return strategy == HelperStrategy.COMMON_WIFI || strategy == HelperStrategy.PHONE_HOTSPOT || strategy == HelperStrategy.HEADUNIT_HOTSPOT
    }


    override fun start(noInfoToasts: Boolean) {
        AppLog.i("WifiLauncher: Using strategy $strategy.")
        ConnectionStageTracker.report(ConnectionStage.SEARCHING)

        when (strategy) {
            HelperStrategy.COMMON_WIFI -> { /* #startDiscovery(oneShot = false) handled by SharedServices */ }
            HelperStrategy.WIFI_DIRECT -> {
                val wifiManager = service.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val wifiDirect = manager.sharedServices.wifiDirectManager!!

                if (wifiManager.isWifiEnabled) {
                    ConnectionStageTracker.report(ConnectionStage.CREATING_NETWORK)
                    wifiDirect.makeVisible()
                } else if (!noInfoToasts) {
                    ToastUtils.showToast(service, service.getString(R.string.wifi_disabled_info), Toast.LENGTH_SHORT)
                }
            }
            HelperStrategy.NEARBY_DEVICES -> { // Google Nearby
                initNearbyManager()
                nearbyManager?.start()
            }
            HelperStrategy.PHONE_HOTSPOT, HelperStrategy.HEADUNIT_HOTSPOT -> { /* Host/Passive - just wait for connection on WirelessServer port */ }
        }

        // Hotspot logic for Helper mode if enabled (only for Strategy 4: Headunit Hotspot)
        if (settings.autoEnableHotspot && strategy == HelperStrategy.HEADUNIT_HOTSPOT) {
            service.serviceScope.launch {
                AppLog.i("AapService: Auto-enabling hotspot for Helper mode...")
                ConnectionStageTracker.report(ConnectionStage.PREPARING_NETWORK)
                HotspotManager.setHotspotEnabled(service, true)
            }
        }
    }

    /** A settings retry may overlap association; refreshing must not rebuild its network. */
    fun refreshAfterSettingsRestart() {
        manager.sharedServices.startWirelessServer(this)
        when (strategy) {
            HelperStrategy.WIFI_DIRECT -> manager.sharedServices.wifiDirectManager?.refreshHelperGroup()
            HelperStrategy.NEARBY_DEVICES -> nearbyManager?.resumeDiscoveryIfIdle()
            else -> restartDiscovery()
        }
    }

    override fun restartDiscovery() {
        when (strategy) {
            HelperStrategy.NEARBY_DEVICES -> nearbyManager?.start()
            HelperStrategy.WIFI_DIRECT -> {
                val wifiManager = service.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val wifiDirect = manager.sharedServices.wifiDirectManager

                if (wifiManager.isWifiEnabled) {
                    wifiDirect?.makeVisible()
                }
            }
            else -> {
                if (service.discoveryDormantAfterWifiLoss) {
                    AppLog.i(
                        "AapService: link-loss teardown — leaving discovery down until a " +
                            "network comes back, rather than scanning the one that went away."
                    )
                } else {
                    super.restartDiscovery()
                }
            }
        }
    }

    override fun stop(seq: WifiLauncherStopSequence) {
        if (!seq.handledAt(WifiLauncherStopSequence.LAST))
            return

        nearbyManager?.stop()
    }

    private fun initNearbyManager() {
        if (nearbyManager != null)
            return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                nearbyManager = NearbyManager(service, service.serviceScope) { socket, admission ->
                    val appSettings = App.provide(service).settings
                    admission.run { appSettings.saveLastConnection(Settings.CONNECTION_TYPE_NEARBY) }
                    App.provide(service).commManager.connect(socket, admission = admission)
                }
            } catch (e: Exception) {
                AppLog.e("AapService: Failed to init NearbyManager: ${e.message}")
            }
        }
    }
}
