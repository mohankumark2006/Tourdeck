package app.tourdeck.main.settings

import android.content.res.ColorStateList
import androidx.annotation.ColorInt

object SettingsDrawables {
    /** Colors for a checkable control: [checked] when checked, [unchecked] otherwise. */
    fun checkedColors(@ColorInt checked: Int, @ColorInt unchecked: Int): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(checked, unchecked)
    )
}
