package app.tourdeck.os

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.tourdeck.os.design.DeckTheme
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class BluetoothScreensTest : DrawTest() {
    private val radio = FakeRadio()
    private val app = RuntimeEnvironment.getApplication()
    private val on = BluetoothNow(BluetoothPower.On, true, emptyList(), output = SoundOutput.Speaker)

    @Before fun fake() {
        BluetoothHub.radioOf = { radio }
        BluetoothHub.reading = Dispatchers.Main
    }

    @After fun end() {
        BluetoothHub.stop(app)
        BluetoothHub.radioOf = ::AndroidBluetooth
        BluetoothHub.reading = Dispatchers.IO
    }

    private fun page(name: String, now: BluetoothNow, width: Int = 1500, height: Int = 640, onAllow: () -> Unit = {}) =
        show(name, width, height) { DeckTheme { BluetoothScreen(now, Modifier.fillMaxSize(), onAllow) } }

    private fun Shown.says(text: String) = assertTrue("$text in ${texts().map { it.first }}", texts().any { text in it.first })
    private fun Shown.silent(text: String) = assertFalse(text, texts().any { text in it.first })

    @Test fun theHeaderFollowsAndATapOpensThePage() {
        var opened = 0
        BluetoothHub.start(app)
        val header = show("bluetooth-header", 1800, 118) { Header(Modifier.fillMaxSize()) { opened++ } }
        header.node("No device connected")
        radio.connected = listOf(link(1))
        radio.tell()
        header.settle()
        header.node("Helmet connected")
        radio.connected = emptyList()
        radio.tell()
        header.settle()
        header.node("No device connected")
        radio.power = BluetoothPower.Off
        radio.tell()
        header.settle()
        header.tap("Bluetooth is off")
        assertEquals(1, opened)
    }

    @Test fun connectedLooksDifferentFromOn() {
        BluetoothHub.start(app)
        fun cyanIn(name: String) = count(draw(name, 1800, 118) { Header(Modifier.fillMaxSize()) {} }, cyan)
        val before = cyanIn("bluetooth-header-on")
        radio.connected = listOf(link(1))
        radio.tell()
        assertTrue(cyanIn("bluetooth-header-connected") > before + 20)
    }

    @Test fun thePageNamesTheDeviceAndItsUse() {
        val helmet = link(1, "Helmet", "Headset", BluetoothUse.Music, BluetoothUse.Calls)
        val shown = page("bluetooth-connected", on.copy(links = listOf(helmet), soundDevice = true, output = SoundOutput.Bluetooth))
        shown.says("Helmet connected")
        shown.says("Headset · Connected for: music, calls")
        shown.says("Music plays on: Helmet")
        shown.silent("Show device names")
    }

    @Test fun everyStateHasItsPage() {
        page("bluetooth-missing", BluetoothNow(BluetoothPower.Missing)).apply { says("No Bluetooth on this phone"); silent("Open Bluetooth settings") }
        page("bluetooth-off", BluetoothNow(BluetoothPower.Off, true, emptyList())).says("Bluetooth is off")
        page("bluetooth-unknown", BluetoothNow(BluetoothPower.On, true)).says("Bluetooth state not known")
        page("bluetooth-lost", on.copy(lost = BluetoothLost(link(1), 0))).apply { says("No device connected"); says("Helmet disconnected ") }
        page("bluetooth-many", on.copy(links = (1..4).map { link(it, "Helmet $it") })).says("4 devices connected")
    }

    @Test fun thePermissionIsExplainedAndAskedForOnlyByATap() {
        var asked = 0
        val shown = page("bluetooth-not-allowed", BluetoothNow(BluetoothPower.On)) { asked++ }
        shown.says("Nearby devices")
        assertEquals(0, asked)
        shown.tap("Show device names")
        assertEquals(1, asked)
    }

    @Test fun longNamesAndLargeTextStayReadable() {
        val long = on.copy(links = listOf(link(1, "Rider’s very long helmet intercom name 4000 Pro", "Headset", BluetoothUse.Music, BluetoothUse.Calls)))
        val shown = show("bluetooth-large-text", 1500, 640) { TextSize(1.3f) { DeckTheme { BluetoothScreen(long, Modifier.fillMaxSize()) {} } } }
        shown.texts().filter { "very long" !in it.first }.forEach { (text, layout) -> assertFalse(text, cut(layout)) }
    }

    @Test fun theMusicPageSaysWhereTheSoundGoes() {
        radio.output = SoundOutput.Wired
        BluetoothHub.start(app)
        show("music-output", 1500, 640) { MusicScreen(Modifier.fillMaxSize()) }.says("Headphones or cable")
    }
}
