package app.tourdeck.os

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Really draws the cards, on Android 9 (the oldest at hand) and 15. The pictures land in build/cards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], qualifiers = "w900dp-h400dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardsTest {
    private fun draw(name: String, width: Int, height: Int, content: @Composable () -> Unit): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity).apply { setContent(content) }
        activity.setContentView(view, ViewGroup.LayoutParams(width, height))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val file = File("build/cards/${RuntimeEnvironment.getApiLevel()}-$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return picture
    }

    private fun count(picture: Bitmap, test: (Int) -> Boolean): Int {
        var n = 0
        for (y in 0 until picture.height step 2) for (x in 0 until picture.width step 2) if (test(picture.getPixel(x, y))) n++
        return n
    }

    private val cyan = { c: Int -> Color.red(c) < 90 && Color.green(c) > 170 && Color.blue(c) > 190 }
    private val white = { c: Int -> Color.red(c) > 230 && Color.green(c) > 230 && Color.blue(c) > 230 }
    private val yellow = { c: Int -> Color.red(c) > 220 && Color.green(c) in 140..230 && Color.blue(c) < 90 }

    @Test fun theGaugeFillsWithSpeedAndIsEmptyWithoutGps() {
        val fast = draw("speed-78", 520, 520) { Speedometer(78, "", Modifier.fillMaxSize()) }
        val slow = draw("speed-20", 520, 520) { Speedometer(20, "", Modifier.fillMaxSize()) }
        val none = draw("speed-none", 520, 520) { Speedometer(null, "GPS signal lost", Modifier.fillMaxSize()) }
        draw("speed-0", 520, 520) { Speedometer(0, "", Modifier.fillMaxSize()) }
        draw("speed-136", 520, 520) { Speedometer(136, "", Modifier.fillMaxSize()) }
        draw("speed-245", 520, 520) { Speedometer(245, "", Modifier.fillMaxSize()) }
        assertTrue("number", count(fast, white) > 1500)
        assertTrue("arc grows", count(fast, cyan) > count(slow, cyan) * 1.5)
        assertTrue("no number", count(none, white) < count(fast, white) / 3)
        assertTrue("warning", count(none, yellow) > 50)
    }

    @Test fun weatherShowsOnlyWhatItKnows() {
        val loading = draw("weather-loading", 560, 180) { WeatherCard(Weather.Loading, Modifier.fillMaxSize()) }
        val off = draw("weather-unavailable", 560, 180) {
            WeatherCard(Weather.Unavailable("Weather unavailable"), Modifier.fillMaxSize())
        }
        val now = draw("weather-now", 560, 180) {
            WeatherCard(Weather.Now(28, Weather.Sky.PartlyCloudy, "Partly cloudy", "Bengaluru"), Modifier.fillMaxSize())
        }
        assertEquals("no sun while loading", 0, count(loading, yellow))
        assertEquals("no sun without weather", 0, count(off, yellow))
        assertTrue("sun", count(now, yellow) > 50)
        Weather.Sky.entries.forEach { sky ->
            draw("sky-$sky", 560, 180) { WeatherCard(Weather.Now(-3, sky, "$sky", "Leh"), Modifier.fillMaxSize()) }
        }
    }

    @Test fun musicWithoutAccessSaysSo() {
        assertEquals(false, MediaHub.hasAccess)
        draw("music-off", 540, 360) { MusicCard(Modifier.fillMaxSize()) }
        assertEquals("", MediaHub.title)
        assertEquals(false, MediaHub.playing)
        assertNull(MediaHub.liked)
        assertEquals(0L, MediaHub.positionMs())
    }

    @Test fun findsLikeButtonsOnly() {
        assertEquals(false, MediaHub.isLike("ADD_TO_COLLECTION Add to Liked Songs"))
        assertEquals(true, MediaHub.isLike("REMOVE_FROM_COLLECTION Remove from Liked Songs"))
        assertEquals(false, MediaHub.isLike("thumbs_up Like"))
        assertNull(MediaHub.isLike("thumbs_down Dislike"))
        assertNull(MediaHub.isLike("START_RADIO Start radio"))
        assertNull(MediaHub.isLike("TOGGLE_SHUFFLE Shuffle"))
    }

    @Test fun noRouteMeansNoAdvice() {
        Nav.stop()
        assertNull(advice(Drive.Gps.Live))
        // No position yet: the plan fails and says why, without a distance or a time.
        if (Drive.location == null) {
            Nav.plan(Place("Mysuru", "", Point(12.3, 76.6)))
            val said = advice(Drive.Gps.Searching)
            assertNotNull(said)
            assertTrue(said!!.warning)
            Nav.stop()
        }
    }

    @Test fun distancesRoundDown() {
        assertEquals("0.0 km", kilometres(99.0))
        assertEquals("126.4 km", kilometres(126_499.0))
        assertEquals("12,450 km", kilometres(12_450_900.0))
    }
}
