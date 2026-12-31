package app.tourdeck.os

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import app.tourdeck.os.design.DeckMotion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The one place where settings are kept: defaults, saving, damage, reset. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class DeckSettingsTest {
    private val app = RuntimeEnvironment.getApplication()
    private fun file(name: String) = app.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Before @After fun clean() {
        listOf("tourdeck", "navigation").forEach { file(it).edit().clear().commit() }
        DeckSettings.load(app)
    }

    /** What Android does when the process has ended: only the files are left. */
    private fun restart() {
        val kept = DeckSettings.all.map { it.file }.toSet().associateWith { file(it).all.toMap() }
        DeckSettings.reset(app)
        kept.forEach { (name, values) ->
            val to = file(name).edit()
            values.forEach { (key, value) -> when (value) {
                is Boolean -> to.putBoolean(key, value)
                is Int -> to.putInt(key, value)
                is String -> to.putString(key, value)
                else -> error("$key")
            } }
            to.commit()
        }
        assertTrue("really gone from memory", DeckSettings.all.all { it.value == it.default })
        DeckSettings.load(app)
    }

    /** Another allowed value than the default, for each of them. */
    private fun changeAll() = with(DeckSettings) {
        ownBrightness.choose(app, true); brightness.choose(app, 35); keepAwake.choose(app, KeepAwake.Phone)
        screenSide.choose(app, ScreenSide.TopRight); textSize.choose(app, TextSize.Largest); reduceMotion.choose(app, true)
        speedUnit.choose(app, SpeedUnit.Mph); musicCard.choose(app, false); weatherCard.choose(app, false)
        searchCard.choose(app, false); distanceUnit.choose(app, DistanceUnit.Miles); muted.choose(app, true)
        voiceVolume.choose(app, 40); profile.choose(app, "Motorcycle"); reroute.choose(app, false)
        mapUp.choose(app, MapUp.North); voiceOverMusic.choose(app, VoiceOverMusic.Pause); albumPicture.choose(app, false)
        deviceNames.choose(app, false); temperatureUnit.choose(app, TemperatureUnit.Fahrenheit)
        weatherEvery.choose(app, WeatherEvery.Hour); reconnect.choose(app, false)
        assertTrue("none forgotten here", all.none { it.value == it.default })
    }

    @Test fun aNewPhoneBehavesAsBeforeThereWereSettings() = with(DeckSettings) {
        assertFalse(ownBrightness.value)
        assertEquals(KeepAwake.Always, keepAwake.value)
        assertEquals(ScreenSide.Both, screenSide.value)
        assertEquals(TextSize.Phone, textSize.value)
        assertFalse(reduceMotion.value)
        assertEquals(SpeedUnit.Kmh, SpeedUnit.current)
        assertEquals(DistanceUnit.Kilometres, DistanceUnit.current)
        assertEquals(TemperatureUnit.Celsius, TemperatureUnit.current)
        assertTrue(musicCard.value && weatherCard.value && searchCard.value && albumPicture.value && deviceNames.value)
        assertFalse(Nav.muted)
        assertEquals(100, voiceVolume.value)
        assertTrue(reroute.value && reconnect.value)
        assertEquals(MapUp.Heading, mapUp.value)
        assertEquals(VoiceOverMusic.Lower, voiceOverMusic.value)
        assertEquals("what the repository did before", WeatherRepository.REFRESH_MS, weatherEvery.value.minutes * 60_000L)
        assertTrue("nothing is written by reading", file("tourdeck").all.isEmpty() && file("navigation").all.isEmpty())
    }

    @Test fun everyChoiceIsThereAfterARestart() {
        changeAll()
        val chosen = DeckSettings.all.map { it.value }
        restart()
        assertEquals(chosen, DeckSettings.all.map { it.value })
    }

    @Test fun noTwoSettingsShareAPlace() {
        assertEquals(22, DeckSettings.all.size)
        assertEquals(DeckSettings.all.size, DeckSettings.all.map { it.file to it.key }.toSet().size)
    }

    /** What versions before this one have written is read as it is. */
    @Test fun olderChoicesAreKept() {
        file("tourdeck").edit().putString("speedUnit", "Mph").commit()
        file("navigation").edit().putBoolean("muted", true).putString("profile", "Car").commit()
        DeckSettings.load(app)
        assertEquals(SpeedUnit.Mph, SpeedUnit.current)
        assertTrue(Nav.muted)
        assertEquals(TravelProfile.Car, Nav.profile)
    }

    @Test fun damagedValuesGiveTheDefault() {
        changeAll()
        DeckSettings.all.forEach { file(it.file).edit().putString(it.key, "nonsense").commit() }
        DeckSettings.load(app)
        assertEquals(DeckSettings.all.map { it.default }, DeckSettings.all.map { it.value })
        // Another kind of value altogether.
        DeckSettings.all.forEach { file(it.file).edit().putLong(it.key, 7L).commit() }
        DeckSettings.load(app)
        assertEquals(DeckSettings.all.map { it.default }, DeckSettings.all.map { it.value })
        DeckSettings.speedUnit.choose(app, SpeedUnit.Mph)
        DeckSettings.load(app)
        assertEquals("and a new choice repairs it", SpeedUnit.Mph, SpeedUnit.current)
    }

    @Test fun numbersStayInsideTheirLimits() {
        for (wrong in listOf(-5, 0, 19, 101, Int.MAX_VALUE)) {
            file("tourdeck").edit().putInt("brightness", wrong).commit()
            DeckSettings.load(app)
            assertEquals("$wrong", 80, DeckSettings.brightness.value)
        }
        DeckSettings.brightness.choose(app, 0)
        assertEquals("never a black screen", 20, DeckSettings.brightness.value)
        DeckSettings.voiceVolume.choose(app, 500)
        assertEquals(100, DeckSettings.voiceVolume.value)
    }

    @Test fun aFingerOnTheSliderWritesOnlyAtTheEnd() {
        DeckSettings.brightness.choose(app, 50, done = false)
        assertEquals(50, DeckSettings.brightness.value)
        assertFalse(file("tourdeck").contains("brightness"))
        DeckSettings.brightness.choose(app, 55)
        assertEquals(55, file("tourdeck").getInt("brightness", 0))
    }

    @Test fun resetTakesOnlyTheSettings() {
        val others = mapOf("mode" to "USB", "speedLimit" to "80", "panel" to "x")
        file("tourdeck").edit().apply { others.forEach { (key, value) -> putString(key, value) } }.commit()
        file("trip").edit().putString("total", "12450").commit()
        file("access").edit().putBoolean("asked", true).commit()
        changeAll()
        DeckSettings.reset(app)
        assertTrue(DeckSettings.all.all { it.value == it.default })
        assertEquals("what lives in the same file", others, file("tourdeck").all)
        assertTrue(file("navigation").all.isEmpty())
        assertEquals("12450", file("trip").getString("total", null))
        assertTrue(file("access").getBoolean("asked", false))
        DeckSettings.load(app)
        assertTrue("also after a restart", DeckSettings.all.all { it.value == it.default })
    }

    @Test fun aRouteForAProfileNobodyOffersFallsBack() {
        DeckSettings.profile.choose(app, "Motorcycle")
        assertEquals(Routing.profiles.first(), Nav.profile)
    }

    @Test fun lessMotionMeansAtOnce() {
        val before = DeckMotion.quick<Float>()
        DeckSettings.reduceMotion.choose(app, true)
        assertNotEquals(before::class, DeckMotion.quick<Float>()::class)
        assertEquals(DeckMotion.quick<Float>()::class, DeckMotion.gauge()::class)
    }

    @Test fun onlyTheWindowIsChangedAndNeverThePhone() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val phone = android.provider.Settings.System.getInt(app.contentResolver, "screen_brightness", -7)
        DeckDisplay.apply(activity)
        assertEquals("the phone decides", -1f, activity.window.attributes.screenBrightness, 0f)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)
        assertEquals(R.style.os_DeckTurn, activity.window.attributes.windowAnimations)
        DeckSettings.reduceMotion.choose(app, true)
        DeckSettings.brightness.choose(app, 40)
        DeckDisplay.apply(activity)
        assertEquals("no movement between screens either", R.style.os_DeckTurnStill, activity.window.attributes.windowAnimations)
        assertEquals("not before it is switched on", -1f, activity.window.attributes.screenBrightness, 0f)
        DeckSettings.ownBrightness.choose(app, true)
        DeckSettings.screenSide.choose(app, ScreenSide.TopRight)
        DeckDisplay.apply(activity)
        assertEquals(0.4f, activity.window.attributes.screenBrightness, 0.001f)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, activity.requestedOrientation)
        DeckSettings.reset(app)
        DeckDisplay.apply(activity)
        assertEquals(-1f, activity.window.attributes.screenBrightness, 0f)
        assertEquals(phone, android.provider.Settings.System.getInt(app.contentResolver, "screen_brightness", -7))

        fun on(navigating: Boolean) = DeckDisplay.staysOn(navigating)
        assertTrue(on(false) && on(true))
        DeckSettings.keepAwake.choose(app, KeepAwake.Navigating)
        assertTrue(!on(false) && on(true))
        DeckSettings.keepAwake.choose(app, KeepAwake.Phone)
        assertTrue(!on(false) && !on(true))
    }
}
