package app.tourdeck.os

import android.app.Activity
import android.media.session.PlaybackState
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A made-up phone. It reports nothing by itself: a test changes it and then calls [tell]. */
internal class FakeRadio : BluetoothRadio {
    override var power = BluetoothPower.On
    override var allowed = true
    override var soundDevice = false
    override var output = SoundOutput.Speaker
    var connected: List<BluetoothLink>? = emptyList()
    var onChange: (() -> Unit)? = null
    var listens = 0
    var reads = 0
    /** Runs while the hub reads, as if it happened just then. */
    var meanwhile: () -> Unit = {}

    override fun listen(onChange: () -> Unit) { this.onChange = onChange; listens++ }
    override fun links() = connected.also { reads++; meanwhile() }
    override fun letGo() { onChange = null }
    fun tell() { onChange?.invoke(); shadowOf(Looper.getMainLooper()).idle() }
}

internal fun link(id: Any, name: String? = "Helmet", kind: String? = "Headset", vararg uses: BluetoothUse = arrayOf(BluetoothUse.Music)) =
    BluetoothLink(id, name, kind, uses.toSet())

/** Everything here is simulated. No real Bluetooth device takes part. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class BluetoothHubTest {
    private val radio = FakeRadio()
    private val first = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val second = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val now get() = BluetoothHub.now.value

    @Before fun fake() {
        BluetoothHub.radioOf = { radio }
        BluetoothHub.reading = Dispatchers.Main
        BluetoothHub.clock = { 5_000 }
    }

    @After fun end() {
        listOf(first, second).forEach { BluetoothHub.stop(it); MediaHub.stop(it) }
        MediaHub.forget()
        BluetoothHub.radioOf = ::AndroidBluetooth
        BluetoothHub.reading = Dispatchers.IO
        BluetoothHub.clock = System::currentTimeMillis
    }

    private fun start() { BluetoothHub.start(first); shadowOf(Looper.getMainLooper()).idle() }

    @Test fun aPhoneWithoutBluetooth() {
        radio.power = BluetoothPower.Missing
        start()
        assertEquals(BluetoothState.Unavailable, now.state)
        assertEquals("nothing to ask", 0, radio.reads)
    }

    @Test fun offAndOnWhileTheScreenIsOpen() {
        radio.power = BluetoothPower.Off
        start()
        assertEquals(BluetoothState.Off, now.state)
        radio.power = BluetoothPower.On
        radio.tell()
        assertEquals(BluetoothState.NoDevice, now.state)
        radio.power = BluetoothPower.Off
        radio.tell()
        assertEquals(BluetoothState.Off, now.state)
    }

    @Test fun onIsNotConnected() {
        start()
        assertEquals(BluetoothState.NoDevice, now.state)
        assertEquals("No device connected", now.summary)
    }

    @Test fun withoutThePermissionOnlyTheRadioAndTheSoundAreKnown() {
        radio.allowed = false
        radio.connected = listOf(link(1))
        start()
        assertEquals(BluetoothState.NotAllowed, now.state)
        assertEquals("Bluetooth is on", now.summary)
        assertEquals("not even asked", 0, radio.reads)
        radio.soundDevice = true
        radio.tell()
        assertEquals(BluetoothState.Connected, now.state)
        assertEquals("Sound device connected", now.summary)
    }

    @Test fun thePermissionGivenAndTakenBack() {
        radio.allowed = false
        radio.connected = listOf(link(1))
        start()
        radio.allowed = true
        BluetoothHub.check()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Helmet connected", now.summary)
        radio.allowed = false
        radio.tell()
        assertEquals(BluetoothState.NotAllowed, now.state)
        assertNull("the name goes too", now.links)
        assertNull("and it is not called disconnected", now.lost)
    }

    @Test fun aDeviceComesAndGoes() {
        start()
        radio.connected = listOf(link(1))
        radio.tell()
        assertEquals(BluetoothState.Connected, now.state)
        assertNull(now.lost)
        radio.connected = emptyList()
        radio.tell()
        assertEquals(BluetoothState.NoDevice, now.state)
        assertEquals("Helmet", now.lost?.device?.name)
        assertEquals(5_000L, now.lost?.at)
        radio.connected = listOf(link(1))
        radio.tell()
        assertNull("it is back", now.lost)
    }

    @Test fun switchingOffDisconnects() {
        radio.connected = listOf(link(1))
        start()
        radio.power = BluetoothPower.Off
        radio.tell()
        assertEquals(BluetoothState.Off, now.state)
        assertTrue(now.links!!.isEmpty())
        assertEquals("Helmet", now.lost?.device?.name)
        // Android has not said yet what connects again.
        radio.power = BluetoothPower.On
        radio.connected = null
        radio.tell()
        assertEquals(BluetoothState.Unknown, now.state)
    }

    @Test fun offWhileReadingDoesNotLeaveADevice() {
        radio.connected = listOf(link(1))
        radio.meanwhile = { radio.power = BluetoothPower.Off }
        start()
        radio.tell()
        assertEquals(BluetoothState.Off, now.state)
        assertTrue(now.links.isNullOrEmpty())
    }

    @Test fun severalDevicesAndOneOfThemLeaves() {
        radio.connected = listOf(link(1), link(2, "Watch", uses = arrayOf(BluetoothUse.Data)))
        start()
        assertEquals("2 devices connected", now.summary)
        radio.connected = listOf(link(2, "Watch", uses = arrayOf(BluetoothUse.Data)))
        radio.tell()
        assertEquals("Watch connected", now.summary)
        assertEquals("Helmet", now.lost?.device?.name)
    }

    @Test fun twoWithTheSameNameAreTwo() {
        radio.connected = listOf(link(1), link(2))
        start()
        radio.connected = listOf(link(2))
        radio.tell()
        assertEquals(1, now.lost?.device?.id)
    }

    @Test fun noNameAndNoAddressInstead() {
        val bare = link("00:11:22:33:44:55", null, null)
        assertEquals("Unnamed device", bare.title)
        assertEquals("Headset", link(1, null).title)
        assertFalse("$bare", "11:22" in BluetoothNow(links = listOf(bare), lost = BluetoothLost(bare, 0)).toString())
    }

    @Test fun whatAndroidDoesNotSayIsUnknown() {
        radio.connected = null
        start()
        assertEquals(BluetoothState.Unknown, now.state)
        radio.power = BluetoothPower.Unknown
        radio.tell()
        assertEquals(BluetoothState.Unknown, now.state)
    }

    @Test fun connectedAndWhereTheMusicPlaysAreTwoThings() {
        radio.connected = listOf(link(1))
        radio.soundDevice = true
        radio.output = SoundOutput.Bluetooth
        start()
        assertEquals("Helmet", now.outputName)
        radio.output = SoundOutput.Speaker
        radio.tell()
        assertEquals(BluetoothState.Connected, now.state)
        assertEquals("Phone speaker", now.outputName)
        radio.output = SoundOutput.Wired
        radio.tell()
        assertEquals("Headphones or cable", now.outputName)
        // With two of them nobody says which one it is.
        radio.output = SoundOutput.Bluetooth
        radio.connected = listOf(link(1), link(2, "Speaker"))
        radio.tell()
        assertEquals("Bluetooth", now.outputName)
        radio.connected = listOf(link(1, uses = arrayOf(BluetoothUse.Calls)))
        radio.tell()
        assertEquals("a headset for calls plays no music", "Bluetooth", now.outputName)
    }

    @Test fun theMusicIsLeftAlone() {
        val player = FakePlayer().song("Song")
        player.state = PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build()
        MediaHub.start(first)
        MediaHub.follow(listOf(player))
        radio.connected = listOf(link(1))
        radio.output = SoundOutput.Bluetooth
        start()
        radio.connected = emptyList()
        radio.output = SoundOutput.Speaker
        radio.tell()
        assertEquals("Song", MediaHub.title)
        assertTrue("goes on, on the speaker", MediaHub.playing)
        radio.connected = listOf(link(1))
        radio.tell()
        assertEquals("nothing was started or stopped", emptyList<String>(), player.did)
        assertNotNull(player.listener)
    }

    @Test fun theSameNewsTwiceIsOne() {
        radio.connected = listOf(link(1))
        start()
        val seen = mutableListOf<BluetoothNow>()
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch { BluetoothHub.now.collect(seen::add) }
        shadowOf(Looper.getMainLooper()).idle()
        val reads = radio.reads
        // One connection makes Android send several messages at once.
        repeat(20) { radio.onChange?.invoke() }
        shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
        assertEquals(1, seen.size)
        assertTrue("${radio.reads - reads} looks", radio.reads - reads <= 2)
    }

    @Test fun itListensOnceAndLetsGo() {
        start()
        BluetoothHub.start(first)
        assertEquals(1, radio.listens)
        BluetoothHub.start(second)
        BluetoothHub.stop(first)
        assertNotNull("the new screen still looks", radio.onChange)
        BluetoothHub.stop(second)
        assertNull(radio.onChange)
        BluetoothHub.stop(second)
    }

    @Test fun nothingOldIsShownAfterTheBackground() {
        radio.connected = listOf(link(1))
        start()
        BluetoothHub.stop(first)
        assertEquals(BluetoothNow(), now)
        // It left while nobody looked.
        radio.connected = emptyList()
        start()
        assertEquals(BluetoothState.NoDevice, now.state)
        assertNull(now.lost)
    }
}
