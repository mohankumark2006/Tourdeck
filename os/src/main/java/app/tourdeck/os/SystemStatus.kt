package app.tourdeck.os

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Date

/**
 * What the header shows. Android reports every change; nothing here asks again and again, and nothing needs a
 * permission the app did not already have. Works while the dashboard is on screen. Bluetooth is in [BluetoothHub].
 */
internal object SystemStatus {
    enum class Net { None, Wifi, Mobile, Other }

    var time by mutableStateOf("")
        private set
    var net by mutableStateOf(Net.None)
        private set
    /** Android has checked that the connection really reaches the internet. */
    var online by mutableStateOf(false)
        private set

    private var context: Context? = null
    /** The screen this runs for. A new dashboard can start before the old one stops. */
    private var owner: Any? = null
    val running get() = context != null

    private val clock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                LocationManager.PROVIDERS_CHANGED_ACTION -> Drive.check(context)
                else -> readTime(context)
            }
        }
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, now: NetworkCapabilities) = readNet(now)
        override fun onLost(network: Network) = readNet(null)
    }

    fun start(from: Context) {
        owner = from
        if (context != null) return Drive.check(from)
        val app = from.applicationContext
        context = app
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(app, clock, filter, ContextCompat.RECEIVER_EXPORTED)
        val connections = app.getSystemService(ConnectivityManager::class.java)
        readNet(connections.getNetworkCapabilities(connections.activeNetwork))
        connections.registerDefaultNetworkCallback(network, Handler(Looper.getMainLooper()))
        readTime(app)
        Drive.check(app)
    }

    fun stop(from: Context) {
        if (owner !== from) return
        owner = null
        val app = context ?: return
        context = null
        app.unregisterReceiver(clock)
        app.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network)
    }

    private fun readTime(context: Context) {
        time = DateFormat.getTimeFormat(context).format(Date())
    }

    private fun readNet(now: NetworkCapabilities?) {
        net = when {
            now == null -> Net.None
            now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Net.Wifi
            now.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Net.Mobile
            else -> Net.Other
        }
        online = now?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}
