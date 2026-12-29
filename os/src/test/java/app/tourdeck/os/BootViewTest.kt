package app.tourdeck.os

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Really draws the boot screen, on Android 9 (the oldest at hand) and 15. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BootViewTest {
    private var gone = 0
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val boot = BootView(activity) { gone++ }
    private val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)

    private fun show() {
        // In a window, or the loaded pictures are never handed over.
        activity.setContentView(boot, ViewGroup.LayoutParams(WIDTH, HEIGHT))
        shadowOf(Looper.getMainLooper()).idle()
        boot.layout(0, 0, WIDTH, HEIGHT)
        Thread.sleep(PICTURES_LOADED_MS)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun play(ms: Int) = repeat(ms / 16) {
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 16)
        boot.draw(Canvas(picture))
    }

    private fun lit(left: Int, top: Int, right: Int, bottom: Int): Int {
        var count = 0
        for (y in top until bottom step 2) for (x in left until right step 2) {
            if (Color.blue(picture.getPixel(x, y)) > 128) count++
        }
        return count
    }

    @Test fun itStartsBlackAndEndsWithLogoNameAndLine() {
        show()
        boot.draw(Canvas(picture))
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) assertEquals(0, lit(0, 0, WIDTH, HEIGHT))
        BootStep.entries.forEach(boot::done)
        play(980)
        assertTrue("logo", lit(300, 40, 1000, 380) > 2000)
        assertTrue("name", lit(300, 380, 1000, 450) > 500)
        val line = HEIGHT * 975 / 1024
        assertTrue("loading line", lit(400, line - 3, 900, line + 3) > 200)
    }

    @Test fun leavingTheAppTakesItAwayOnce() {
        show()
        boot.remove()
        boot.remove()
        assertNull(boot.parent)
        assertEquals(1, gone)
    }

    private companion object {
        const val WIDTH = 1280
        const val HEIGHT = 720
        const val PICTURES_LOADED_MS = 1500L
    }
}
