package app.tourdeck.os

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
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
 * permission the app did not already have. Works while the dashboard is on screen.
 */
internal object SystemStatus {
    enum class Bluetooth { Off, On, Connected }
    enum class Net { None, Wifi, Mobile, Other }

    var time by mutableStateOf("")
        private set
    var bluetooth by mutableStateOf(Bluetooth.Off)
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
                BluetoothAdapter.ACTION_STATE_CHANGED -> readBluetooth(context)
                LocationManager.PROVIDERS_CHANGED_ACTION -> Drive.check(context)
                else -> readTime(context)
            }
        }
    }

    private val audio = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = context?.let(::readBluetooth) ?: Unit
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = context?.let(::readBluetooth) ?: Unit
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
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(app, clock, filter, ContextCompat.RECEIVER_EXPORTED)
        app.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audio, null)
        val connections = app.getSystemService(ConnectivityManager::class.java)
        readNet(connections.getNetworkCapabilities(connections.activeNetwork))
        connections.registerDefaultNetworkCallback(network, Handler(Looper.getMainLooper()))
        readTime(app)
        readBluetooth(app)
        Drive.check(app)
    }

    fun stop(from: Context) {
        if (owner !== from) return
        owner = null
        val app = context ?: return
        context = null
        app.unregisterReceiver(clock)
        app.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audio)
        app.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network)
    }

    private fun readTime(context: Context) {
        time = DateFormat.getTimeFormat(context).format(Date())
    }

    /** Which device it is would need another permission. That sound goes to one can be seen without. */
    private fun readBluetooth(context: Context) {
        val on = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        val sound = context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { it.type in BLUETOOTH_SOUND }
        bluetooth = if (!on) Bluetooth.Off else if (sound) Bluetooth.Connected else Bluetooth.On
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

    private val BLUETOOTH_SOUND = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER
    )
}
