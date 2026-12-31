package app.tourdeck.os

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect

/** The display choices, for one window of the app. Android's own brightness and rotation settings are never changed. */
object DeckDisplay {
    fun apply(activity: Activity) = apply(activity, light, side, turns)

    private val turns get() = if (DeckSettings.reduceMotion.value) R.style.os_DeckTurnStill else R.style.os_DeckTurn

    /** How this screen follows the one before and gives way to the next. */
    fun turn(activity: Activity) = turn(activity, turns)

    private fun turn(activity: Activity, turns: Int) {
        if (activity.window.attributes.windowAnimations != turns) activity.window.setWindowAnimations(turns)
    }

    /** Right after the dashboard was called to the front: it comes from the other side. */
    @Suppress("DEPRECATION")
    fun turnBack(activity: Activity) {
        if (!DeckSettings.reduceMotion.value) activity.overridePendingTransition(R.anim.os_deck_back, R.anim.os_deck_stay)
    }

    private val light get() = if (DeckSettings.ownBrightness.value) DeckSettings.brightness.value / 100f
        else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    private val side get() = when (DeckSettings.screenSide.value) {
        ScreenSide.Both -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        ScreenSide.TopLeft -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        ScreenSide.TopRight -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
    }

    private fun apply(activity: Activity, light: Float, side: Int, turns: Int) {
        turn(activity, turns)
        val window = activity.window
        if (window.attributes.screenBrightness != light) window.attributes = window.attributes.apply { screenBrightness = light }
        if (activity.requestedOrientation != side) activity.requestedOrientation = side
    }

    /** For the dashboard only. The other pages follow Android's screen timeout. */
    internal fun staysOn(navigating: Boolean) = when (DeckSettings.keepAwake.value) {
        KeepAwake.Always -> true
        KeepAwake.Navigating -> navigating
        KeepAwake.Phone -> false
    }

    /**
     * Follows every change at once, also while a finger is on the slider. The choices are read here and not in the effect:
     * only what is read while composing brings a new round.
     */
    @Composable
    internal fun Follow(activity: Activity) {
        val light = light
        val side = side
        val turns = turns
        SideEffect { apply(activity, light, side, turns) }
    }

    @Composable
    internal fun KeepOn(activity: Activity, navigating: Boolean) {
        val on = staysOn(navigating)
        SideEffect {
            val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            if (on) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
        }
    }
}
