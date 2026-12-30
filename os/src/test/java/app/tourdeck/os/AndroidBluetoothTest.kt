package app.tourdeck.os

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.media.AudioDeviceInfo
import android.os.Build
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBluetoothDevice

/** The reader against Robolectric's simulated Android. No real radio and no real device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class AndroidBluetoothTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter = manager.adapter
    private val music = Shadow.newInstanceOf(BluetoothA2dp::class.java)
    private val calls = Shadow.newInstanceOf(BluetoothHeadset::class.java)
    private val helmet = device("00:11:22:33:44:55", "Helmet")
    private var changes = 0
    private lateinit var radio: AndroidBluetooth
    private val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private fun device(address: String, name: String?): BluetoothDevice =
        ShadowBluetoothDevice.newInstance(address).also { shadowOf(it).setName(name) }

    @Before fun phone() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(true)
        shadowOf(adapter).setProfileProxy(BluetoothProfile.A2DP, music)
        shadowOf(adapter).setProfileProxy(BluetoothProfile.HEADSET, calls)
        radio = AndroidBluetooth(app)
    }

    @After fun leave() { if (receivers() > 0) radio.letGo() }

    private fun listen() { radio.listen { changes++ }; shadowOf(Looper.getMainLooper()).idle() }

    private fun receivers() = shadowOf(app).registeredReceivers.count { it.broadcastReceiver.javaClass.name.contains("AndroidBluetooth") }

    @Test fun pairedIsNotConnected() {
        listen()
        shadowOf(adapter).setBondedDevices(setOf(helmet))
        assertEquals(emptyList<BluetoothLink>(), radio.links())
    }

    @Test fun oneDeviceForMusicAndCallsIsOneDevice() {
        shadowOf(music).addDevice(helmet, BluetoothProfile.STATE_CONNECTED)
        shadowOf(calls).addConnectedDevice(helmet)
        listen()
        val found = radio.links()!!.single()
        assertEquals("Helmet", found.name)
        assertEquals(setOf(BluetoothUse.Music, BluetoothUse.Calls), found.uses)
        assertFalse(found.toString().contains("00:11"))
    }

    @Test fun oneStillConnectingIsNotConnected() {
        shadowOf(music).addDevice(helmet, BluetoothProfile.STATE_CONNECTING)
        listen()
        assertEquals(emptyList<BluetoothLink>(), radio.links())
    }

    @Test fun aWatchHasNoSoundAndIsStillThere() {
        assumeTrue("Robolectric does not simulate this for Android 9", needsPermission)
        shadowOf(manager).addDevice(BluetoothProfile.GATT, BluetoothProfile.STATE_CONNECTED, device("00:00:00:00:00:02", "Watch"))
        listen()
        assertEquals(setOf(BluetoothUse.Data), radio.links()!!.single().uses)
    }

    @Test fun anAddressIsNoName() {
        shadowOf(music).addDevice(device("00:00:00:00:00:03", "00:00:00:00:00:03"), BluetoothProfile.STATE_CONNECTED)
        shadowOf(music).addDevice(device("00:00:00:00:00:04", null), BluetoothProfile.STATE_CONNECTED)
        shadowOf(music).addDevice(device("00:00:00:00:00:05", "  "), BluetoothProfile.STATE_CONNECTED)
        listen()
        assertEquals(listOf(null, null, null), radio.links()!!.map { it.name })
    }

    @Test fun beforeAndroidAnswersNothingIsKnown() {
        assertNull(radio.links())
    }

    /** As on the Android 13 emulator, which offers hearing aids and LE Audio and then never opens them. */
    @Test fun aKindThatNeverAnswersDoesNotHoldUpTheRest() {
        val music = BluetoothProfile.A2DP
        val calls = BluetoothProfile.HEADSET
        assertFalse(AndroidBluetooth.waits(mapOf(music to "open", calls to "open", BluetoothProfile.HEARING_AID to null)))
        assertTrue(AndroidBluetooth.waits(mapOf(music to "open", calls to null)))
        assertTrue(AndroidBluetooth.waits(emptyMap()))
    }

    @Test fun withoutThePermissionNothingIsOpened() {
        assumeTrue("older Android has no such question", needsPermission)
        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(music).addDevice(helmet, BluetoothProfile.STATE_CONNECTED)
        listen()
        assertFalse(radio.allowed)
        assertNull(radio.links())
        assertEquals("the radio itself is known", BluetoothPower.On, radio.power)
        // Given later, while the screen is open.
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        app.sendBroadcast(Intent(BluetoothDevice.ACTION_ACL_CONNECTED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Helmet", radio.links()!!.single().name)
    }

    @Test fun olderAndroidNeedsNoQuestion() {
        assumeTrue(!needsPermission)
        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertTrue(radio.allowed)
    }

    @Test fun everyMessageLeadsToOneLook() {
        listen()
        changes = 0
        listOf(
            BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED, BluetoothDevice.ACTION_ACL_DISCONNECTED
        ).forEach { app.sendBroadcast(Intent(it)) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(4, changes)
    }

    @Test fun everythingIsLetGo() {
        listen()
        assertEquals(1, receivers())
        assertTrue(shadowOf(adapter).hasActiveProfileProxy(BluetoothProfile.A2DP))
        radio.letGo()
        assertEquals(0, receivers())
        assertFalse(shadowOf(adapter).hasActiveProfileProxy(BluetoothProfile.A2DP))
        assertFalse(shadowOf(adapter).hasActiveProfileProxy(BluetoothProfile.HEADSET))
    }

    @Test fun offIsOff() {
        shadowOf(adapter).setEnabled(false)
        listen()
        assertEquals(BluetoothPower.Off, radio.power)
        assertNull("nothing was opened", radio.links())
        shadowOf(adapter).setEnabled(true)
        app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("opened once it is on", emptyList<BluetoothLink>(), radio.links())
    }

    @Test fun whereTheSoundGoes() {
        fun of(vararg types: Int) = AndroidBluetooth.outputOf(types.toList())
        assertEquals(SoundOutput.Bluetooth, of(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(SoundOutput.Wired, of(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(SoundOutput.Speaker, of(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals(SoundOutput.Other, of(AudioDeviceInfo.TYPE_HDMI))
        assertEquals(SoundOutput.Unknown, of())
    }

    @Test fun kindsOfDevices() {
        fun of(code: Int): String? {
            val made = BluetoothClass::class.java.getDeclaredConstructor(Int::class.java).apply { isAccessible = true }.newInstance(code)
            return AndroidBluetooth.kindOf(made)
        }
        assertEquals("Headset", of(BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET))
        assertEquals("Car", of(BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO))
        assertEquals("Watch or wearable", of(BluetoothClass.Device.WEARABLE_WRIST_WATCH))
        assertNull(of(0))
    }
}
