package app.tourdeck.os

import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import app.tourdeck.os.design.DeckTheme
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Really drawn and really tapped. */
class SettingsScreenTest : DrawTest() {
    private val app = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<Destination>()
    private var fps = 1
    private var closed = 0
    private val host = SettingsHost(
        "9.9", listOf(ReceiverChoice("Smoothness", listOf("30 fps", "60 fps"), 1, { fps }, { fps = it })), { opened += it }, {}, { closed++ }
    )

    @Before @After fun clean() {
        DeckSettings.reset(app)
        FakeMaps.host()
    }

    private fun page(page: SettingsPage, width: Int = 1736, height: Int = 824, scale: Float = 1f) =
        show("settings-${page.name}-$width-$scale", width, height) { TextSize(scale) { DeckTheme { SettingsScreen(host, page) } } }

    /** By the action behind it: the row may lie below the edge, where a finger would scroll first. */
    private fun Shown.press(name: String) {
        val node = all(name).firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null } ?: error("No $name")
        node.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    private fun Shown.all(name: String): List<SemanticsNode> =
        nodes().filter { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true }
    private fun Shown.has(text: String) = texts().any { text in it.first }
    private fun Shown.isChosen(name: String) = all(name).any { it.config.getOrNull(SemanticsProperties.Selected) == true }
    private fun Shown.isOn(name: String) =
        all(name).firstNotNullOf { it.config.getOrNull(SemanticsProperties.ToggleableState) } == ToggleableState.On

    @Test fun eightKindsAndNoTextIsCut() {
        assertEquals(
            listOf("Display", "Dashboard", "Navigation", "Audio & Bluetooth", "Weather", "Self Auto", "General", "About"),
            SettingsPage.entries.map { it.label }
        )
        // A usual phone, a small one, and the phone's largest text.
        for ((width, height, scale) in listOf(Triple(1736, 824, 1f), Triple(1280, 640, 1f), Triple(1736, 824, 2f)))
            SettingsPage.entries.forEach { page ->
                val shown = page(page, width, height, scale)
                shown.texts().forEach { (text, laid) -> assertFalse("$page $width x$scale: $text", cut(laid)) }
                shown.nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null }.forEach {
                    assertTrue("$page ${it.config.getOrNull(SemanticsProperties.Text)} ${it.size}", it.size.height >= 95 && it.size.width >= 95)
                }
            }
    }

    @Test fun aTapChoosesShowsAndKeeps() {
        val shown = page(SettingsPage.Dashboard)
        assertTrue(shown.isChosen("km/h") && !shown.isChosen("mph"))
        shown.tap("mph")
        assertTrue(shown.isChosen("mph") && !shown.isChosen("km/h"))
        assertEquals(SpeedUnit.Mph, SpeedUnit.current)
        assertEquals("Mph", app.getSharedPreferences("tourdeck", 0).getString("speedUnit", null))
        assertTrue(shown.isOn("Music card"))
        shown.press("Music card")
        assertFalse(shown.isOn("Music card") || DeckSettings.musicCard.value)
    }

    @Test fun theCardsLiveInOnePlaceWhereverTheyAreShown() {
        val dashboard = page(SettingsPage.Dashboard)
        val weather = page(SettingsPage.Weather)
        weather.press("Weather card")
        dashboard.settle()
        assertFalse(dashboard.isOn("Weather card"))
    }

    @Test fun theVoiceSwitchReadsTheRightWayRound() {
        val shown = page(SettingsPage.Navigation)
        assertTrue(shown.isOn("Spoken directions"))
        shown.press("Spoken directions")
        assertTrue(Nav.muted)
        assertFalse(shown.isOn("Spoken directions"))
        assertTrue("one provider, so nothing to choose", shown.has("Routes are made for: Car"))
    }

    @Test fun theReceiverKeepsItsOwnChoices() {
        val shown = page(SettingsPage.SelfAuto)
        assertTrue(shown.isChosen("60 fps"))
        shown.press("30 fps")
        assertEquals(0, fps)
        assertTrue(shown.isChosen("30 fps"))
    }

    @Test fun resetAsksFirst() {
        DeckSettings.speedUnit.choose(app, SpeedUnit.Mph)
        fps = 0
        val shown = page(SettingsPage.General)
        shown.press("Reset all settings")
        assertTrue(shown.has("odometer") && shown.has("trips"))
        assertEquals("nothing yet", SpeedUnit.Mph, SpeedUnit.current)
        shown.press("Cancel")
        assertFalse(shown.has("Reset all settings?"))
        assertEquals(SpeedUnit.Mph to 0, SpeedUnit.current to fps)
        shown.press("Reset all settings")
        shown.press("Reset")
        assertFalse(shown.has("Reset all settings?"))
        assertEquals(SpeedUnit.Kmh to 1, SpeedUnit.current to fps)
    }

    @Test fun permissionsAreOnlyShownAndChangedInAndroid() {
        shadowOf(app).denyPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        val general = page(SettingsPage.General)
        assertTrue(general.has("Not allowed. For speed, map, trips and weather"))
        val weather = page(SettingsPage.Weather)
        assertTrue(weather.has("Without a place there is no weather"))
        SettingsPage.entries.forEach { page(it) }
        assertNull("no page asks or opens anything by itself", shadowOf(app).nextStartedActivity)
        weather.press("Location for the weather")
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test fun rowsLeadToTheirPages() {
        page(SettingsPage.Audio).press("Bluetooth")
        page(SettingsPage.Weather).press("Forecast")
        val about = page(SettingsPage.About)
        assertTrue(about.has("9.9") && about.has("No ads"))
        about.press("Licences and credits")
        assertEquals(listOf(Destination.Bluetooth, Destination.Weather, Destination.About), opened)
        about.press("Back")
        assertEquals(1, closed)
        page(SettingsPage.Audio).press("Android's Bluetooth settings")
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test fun otherScreensFollowAtOnce() {
        val card = show("units-weather", 560, 180) { WeatherCard(WeatherSamples.report(), Modifier.fillMaxSize()) {} }
        assertTrue(card.has("24°C") && card.has("12 km/h"))
        DeckSettings.temperatureUnit.choose(app, TemperatureUnit.Fahrenheit)
        DeckSettings.speedUnit.choose(app, SpeedUnit.Mph)
        card.settle()
        assertTrue("${card.texts().map { it.first }}", card.has("°F") && card.has("mph") && !card.has("°C"))
        val ride = show("units-ride", 1100, 130) { RideBar(Modifier.fillMaxSize()) {} }
        assertTrue(ride.has(" km"))
        DeckSettings.distanceUnit.choose(app, DistanceUnit.Miles)
        ride.settle()
        assertTrue(ride.has(" mi") && !ride.has(" km"))
    }

    @Test fun deviceNamesCanStayPrivate() {
        val link = BluetoothLink("id", "Test helmet", "Headset", setOf(BluetoothUse.Music))
        val now = BluetoothNow(BluetoothPower.On, true, listOf(link), true, SoundOutput.Bluetooth)
        assertEquals("Test helmet connected" to "Test helmet", now.summary to now.outputName)
        DeckSettings.deviceNames.choose(app, false)
        assertEquals("Headset connected" to "Bluetooth", now.summary to now.outputName)
        assertEquals("Bluetooth device", link.copy(kind = null).title)
    }

    @Test fun theListShowsThatItGoesOn() {
        for (room in 150..383) {
            val shown = room / kindHeight(room.toFloat())
            assertEquals("$room", 0.5f, shown % 1, 0.01f)
            assertTrue("$room", kindHeight(room.toFloat()) >= 48f)
        }
        assertEquals("all of them fit", 48f, kindHeight(384f), 0f)
    }

    /** Without leaving the page and coming back. */
    @Test fun theWindowFollowsWhileItIsOpen() {
        lateinit var window: android.app.Activity
        var navigating by mutableStateOf(false)
        val shown = show("window", 200, 100) {
            window = LocalActivity.current!!
            DeckDisplay.Follow(window)
            DeckDisplay.KeepOn(window, navigating)
        }
        fun light() = window.window.attributes.screenBrightness
        fun on() = window.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        assertTrue(light() == -1f && on())
        DeckSettings.ownBrightness.choose(app, true)
        shown.settle()
        assertEquals(0.8f, light(), 0.001f)
        DeckSettings.brightness.choose(app, 45, done = false)
        shown.settle()
        assertEquals("under the finger", 0.45f, light(), 0.001f)
        DeckSettings.screenSide.choose(app, ScreenSide.TopLeft)
        DeckSettings.keepAwake.choose(app, KeepAwake.Navigating)
        shown.settle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, window.requestedOrientation)
        assertFalse(on())
        navigating = true
        shown.settle()
        assertTrue(on())
        DeckSettings.reset(app)
        shown.settle()
        assertEquals(-1f, light(), 0f)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, window.requestedOrientation)
    }

    /** Both cards hidden is the narrowest place for it. */
    @Test fun theRideBarKeepsItsWordsWithoutTheCards() {
        FakeMaps.host(TripNumbers(1_260_000f, 100 * 3_600_000L, 60, 12_450_000.0, TripState.Riding, OdometerState.Ok))
        Drive.refreshTrip()
        for ((width, height) in listOf(868f to 412f, 800f to 480f, 731f to 411f, 640f to 360f, 568f to 320f)) {
            val layout = DeckLayout.of(width, height, showMusic = false, showWeather = false)
            assertTrue("$width: the map gains", layout.map.width > DeckLayout.of(width, height).map.width)
            val bar = show("ride-no-cards-$width", (layout.ride.width * 2).toInt(), (layout.ride.height * 2).toInt()) {
                DeckTheme(layout.unit) { RideBar(Modifier.fillMaxSize()) {} }
            }
            bar.texts().forEach { (text, laid) -> assertFalse("$width $text", cut(laid) || laid.lineCount > 2) }
        }
    }
}
