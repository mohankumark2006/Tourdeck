package app.tourdeck

import app.tourdeck.os.DeckDisplay
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.tourdeck.app.ProjectionRaiseGate

/** Tourdeck's own full-screen pages. */
abstract class TourScreen : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeckDisplay.apply(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        // Settings may have been changed while this page lay underneath.
        DeckDisplay.apply(this)
        ProjectionRaiseGate.noteOurScreenInFront()
    }

    /** False when Android Auto is not on this phone. */
    protected fun openAndroidAutoSettings(): Boolean = try {
        startActivity(Intent().setClassName(
            "com.google.android.projection.gearhead",
            "com.google.android.projection.gearhead.companion.settings.DefaultSettingsActivity"
        ))
        true
    } catch (_: Exception) {
        false
    }

    protected fun day(at: Long): String = DateUtils.formatDateTime(this, at,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME)

    protected fun time(at: Long): String = DateUtils.formatDateTime(this, at, DateUtils.FORMAT_SHOW_TIME)
}

/** Two-line rows. */
class RowAdapter<T>(private val context: Context, private val text: (Int, T) -> Pair<String, String>) : BaseAdapter() {
    var items: List<T> = emptyList()
        set(value) { field = value; notifyDataSetChanged() }
    var selected = -1
        set(value) { field = value; notifyDataSetChanged() }

    override fun getCount() = items.size
    override fun getItem(position: Int): T = items[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, old: View?, parent: ViewGroup): View {
        val row = old ?: View.inflate(context, R.layout.tourdeck_row, null)
        val (title, detail) = text(position, items[position])
        row.findViewById<TextView>(R.id.td_row_title).text = title
        row.findViewById<TextView>(R.id.td_row_detail).text = detail
        row.findViewById<View>(R.id.td_row_body).isSelected = position == selected
        return row
    }
}
