package app.tourdeck.os

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Reads Android's Bluetooth through public calls only. Every message is just a reason to look again; what it says is not
 * believed, so nobody can make up a device with one.
 */
@SuppressLint("MissingPermission") // [allowed] is asked first, and a refusal in between is caught.
internal class AndroidBluetooth(private val context: Context) : BluetoothRadio {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val audio = context.getSystemService(AudioManager::class.java)
    private val router = context.getSystemService(MediaRouter::class.java)
    private var onChange: (() -> Unit)? = null

    /** What Android has opened for us, one for each kind of use. Null while it is still on its way. */
    private val profiles = mutableMapOf<Int, BluetoothProfile?>()

    override val power: BluetoothPower
        get() = try {
            when {
                adapter == null -> BluetoothPower.Missing
                adapter.isEnabled -> BluetoothPower.On
                else -> BluetoothPower.Off
            }
        } catch (_: SecurityException) {
            BluetoothPower.Unknown
        }

    override val allowed get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || Access.has(context, CONNECT)

    override val soundDevice get() = outputs().any { it.type in BLUETOOTH_SOUND }

    private fun outputs() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

    override val output: SoundOutput
        get() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return outputOf(musicOutputs())
            // Older Android names the route in use, but calls everything that is not wireless a speaker.
            val route = router?.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO) ?: return SoundOutput.Unknown
            return when (route.deviceType) {
                MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH -> SoundOutput.Bluetooth
                MediaRouter.RouteInfo.DEVICE_TYPE_SPEAKER ->
                    if (outputs().any { it.type in WIRED }) SoundOutput.Wired else SoundOutput.Speaker
                else -> SoundOutput.Unknown
            }
        }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun musicOutputs() = audio.getAudioDevicesForAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    ).map { it.type }

    private val messages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = changed()
    }

    private val sound = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = changed()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = changed()
    }

    /** Tells when the rider sends the sound elsewhere while the same devices stay connected. Starts no search. */
    private val routes = object : MediaRouter.SimpleCallback() {
        override fun onRouteSelected(router: MediaRouter, type: Int, info: MediaRouter.RouteInfo) = changed()
        override fun onRouteChanged(router: MediaRouter, info: MediaRouter.RouteInfo) = changed()
    }

    private fun changed() {
        openProfiles()
        onChange?.invoke()
    }

    override fun listen(onChange: () -> Unit) {
        this.onChange = onChange
        val filter = IntentFilter().apply { MESSAGES.forEach(::addAction) }
        // Without the permission Android delivers only the first one. No new start is needed once it is given.
        ContextCompat.registerReceiver(context, messages, filter, ContextCompat.RECEIVER_EXPORTED)
        audio.registerAudioDeviceCallback(sound, null)
        router?.addCallback(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, routes)
        openProfiles()
    }

    /** Once for each, as soon as it is allowed. Android keeps them working when the radio goes off and on. */
    private fun openProfiles() {
        if (adapter == null || !allowed || power != BluetoothPower.On) return
        USES.keys.filter { it !in profiles }.forEach { kind ->
            synchronized(profiles) { profiles[kind] = null }
            // Still on its way since an earlier visit: asking again would leave one more behind each time.
            val (ask, new) = synchronized(asks) {
                val old = asks[kind]
                val ask = old ?: Ask(adapter, kind).also { asks[kind] = it }
                ask.owner = this
                ask to (old == null)
            }
            if (!new) {
                synchronized(profiles) { profiles[kind] = ask.working }
                return@forEach
            }
            val there = try {
                adapter.getProfileProxy(context, ask, kind)
            } catch (_: SecurityException) {
                false
            }
            if (there) return@forEach
            // This phone does not have it. It is not asked for again while the screen is open.
            synchronized(asks) { asks.remove(kind) }
            synchronized(profiles) { profiles[kind] = Nothing }
        }
    }

    private fun came(kind: Int, proxy: BluetoothProfile?) {
        synchronized(profiles) { profiles[kind] = proxy }
        onChange?.invoke()
    }

    /**
     * One question to Android for one kind of use. Android keeps it until what it opened is given back. Some phones say yes
     * and never open it, so there is nothing to give back. Such a question stays, and the next screen takes it over.
     */
    private class Ask(private val adapter: BluetoothAdapter, private val kind: Int) : BluetoothProfile.ServiceListener {
        var owner: AndroidBluetooth? = null

        /** Stays when the radio goes off, because it still has to be given back. */
        private var opened: BluetoothProfile? = null

        /** What can be read now. */
        var working: BluetoothProfile? = null
            private set

        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            val to = synchronized(asks) { opened = proxy; working = proxy; owner }
            // Arrived after the screen was left.
            if (to == null) giveBack() else to.came(kind, proxy)
        }

        override fun onServiceDisconnected(profile: Int) {
            synchronized(asks) { working = null; owner }?.came(kind, null)
        }

        fun leave(who: AndroidBluetooth) {
            synchronized(asks) { if (owner !== who) return else owner = null }
            giveBack()
        }

        private fun giveBack() {
            val proxy = synchronized(asks) {
                val it = opened ?: return
                opened = null
                working = null
                asks.remove(kind)
                it
            }
            adapter.closeProfileProxy(kind, proxy)
        }
    }

    override fun links(): List<BluetoothLink>? {
        val open = synchronized(profiles) { profiles.toMap() }
        val found = linkedMapOf<BluetoothDevice, MutableSet<BluetoothUse>>()
        var answers = 0
        fun add(use: BluetoothUse, read: () -> List<BluetoothDevice>?) = try {
            read()?.also { answers++ }?.forEach { found.getOrPut(it) { sortedSetOf() } += use }
        } catch (_: SecurityException) {
            // Taken back this very moment.
        } catch (_: IllegalArgumentException) {
            // A kind of connection this phone does not know.
        }
        open.forEach { (kind, proxy) -> if (proxy != null && proxy !== Nothing) add(USES.getValue(kind)) { proxy.connectedDevices } }
        val profilesSaid = answers
        // Watches, tyre sensors and buttons connect without any of the above.
        add(BluetoothUse.Data) {
            context.getSystemService(BluetoothManager::class.java)?.getConnectedDevices(BluetoothProfile.GATT)
        }
        // "None" needs an answer about music and calls. The others may never answer, although the phone offers them. A
        // device that was found is there in any case.
        if (found.isEmpty() && (waits(open) || profilesSaid == 0)) return null
        return found.map { (device, uses) -> describe(device, uses) }.sortedBy { it.uses.minOrNull() }
    }

    private fun describe(device: BluetoothDevice, uses: Set<BluetoothUse>): BluetoothLink {
        val (name, kind) = try {
            device.name to device.bluetoothClass
        } catch (_: SecurityException) {
            null to null
        }
        // Some devices send their address as their name.
        val clean = name?.trim()?.takeIf { it.isNotEmpty() && !it.equals(device.address, true) && !ADDRESS.matches(it) }
        return BluetoothLink(device.address, clean, kind?.let(::kindOf), uses)
    }

    override fun letGo() {
        onChange = null
        context.unregisterReceiver(messages)
        audio.unregisterAudioDeviceCallback(sound)
        router?.removeCallback(routes)
        synchronized(profiles) { profiles.clear() }
        synchronized(asks) { asks.values.toList() }.forEach { it.leave(this) }
    }

    /** Stands for a kind of connection that this phone does not offer. */
    private object Nothing : BluetoothProfile {
        override fun getConnectedDevices() = emptyList<BluetoothDevice>()
        override fun getDevicesMatchingConnectionStates(states: IntArray?) = emptyList<BluetoothDevice>()
        override fun getConnectionState(device: BluetoothDevice?) = BluetoothProfile.STATE_DISCONNECTED
    }

    companion object {
        /** At most one for each kind in the whole app. */
        private val asks = mutableMapOf<Int, Ask>()

        const val CONNECT = Manifest.permission.BLUETOOTH_CONNECT

        private val ADDRESS = Regex("([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}")

        private val USES = buildMap {
            put(BluetoothProfile.A2DP, BluetoothUse.Music)
            put(BluetoothProfile.HEADSET, BluetoothUse.Calls)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(BluetoothProfile.HEARING_AID, BluetoothUse.HearingAid)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) put(BluetoothProfile.LE_AUDIO, BluetoothUse.LeAudio)
        }

        /** The last two exist since Android 10 and 13. A name nobody sends does no harm on an older one. */
        private val MESSAGES = listOf(
            BluetoothAdapter.ACTION_STATE_CHANGED,
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED, BluetoothDevice.ACTION_NAME_CHANGED,
            "android.bluetooth.hearingaid.profile.action.CONNECTION_STATE_CHANGED",
            "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED"
        )

        private val BLUETOOTH_SOUND = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER
        )
        private val WIRED = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL
        )

        /** Of the outputs Android would use for music now. */
        internal fun outputOf(types: List<Int>) = when {
            types.isEmpty() -> SoundOutput.Unknown
            types.any { it in BLUETOOTH_SOUND } -> SoundOutput.Bluetooth
            types.any { it in WIRED } -> SoundOutput.Wired
            types.any { it == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || it == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE } ->
                SoundOutput.Speaker
            else -> SoundOutput.Other
        }

        /** Something is still on its way that could say more. */
        internal fun waits(open: Map<Int, Any?>) = listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET).any { open[it] == null }

        internal fun kindOf(of: BluetoothClass): String? = when (of.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> "Car"
            BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> "Headset"
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> "Headphones"
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> "Speaker"
            else -> when (of.majorDeviceClass) {
                BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio device"
                BluetoothClass.Device.Major.WEARABLE -> "Watch or wearable"
                BluetoothClass.Device.Major.PHONE -> "Phone"
                BluetoothClass.Device.Major.COMPUTER -> "Computer"
                BluetoothClass.Device.Major.PERIPHERAL -> "Remote or keyboard"
                else -> null
            }
        }
    }
}
