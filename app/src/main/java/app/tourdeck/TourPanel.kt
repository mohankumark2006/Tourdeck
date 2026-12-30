package app.tourdeck

import app.tourdeck.os.Destination
import app.tourdeck.os.R as OsR
import app.tourdeck.os.SpeedUnit
import app.tourdeck.os.TourDeckOs
import app.tourdeck.os.TripState
import app.tourdeck.os.rideDistance
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import app.tourdeck.App
import app.tourdeck.R
import app.tourdeck.utils.Settings
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlin.math.roundToInt

/** The driving panel beside Android Auto. Android Auto is told to leave this strip of the screen free. */
class TourPanel private constructor(private val activity: Activity, onExit: () -> Unit) {

    private val settings = App.provide(activity).settings
    private val panel: View
    private val showTab: View
    private val speed: TextView
    private val unit: TextView
    private val trip: TextView
    private val tripLabel: TextView
    private val driving: TextView
    private val average: TextView
    private val breakIn: TextView
    private val battery: TextView
    private var ticks = 0

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            panel.postDelayed(this, 1_000)
        }
    }

    init {
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val inflater = LayoutInflater.from(activity)
        panel = inflater.inflate(R.layout.tourdeck_panel, root, false)
        showTab = inflater.inflate(R.layout.tourdeck_panel_tab, root, false)
        speed = panel.findViewById(R.id.td_speed)
        unit = panel.findViewById(R.id.td_unit)
        trip = panel.findViewById(R.id.td_trip)
        tripLabel = panel.findViewById(R.id.td_trip_label)
        driving = panel.findViewById(R.id.td_driving)
        average = panel.findViewById(R.id.td_average)
        breakIn = panel.findViewById(R.id.td_break)
        battery = panel.findViewById(R.id.td_battery)
        root.addView(panel, FrameLayout.LayoutParams(
            widthPx(activity), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT))
        root.addView(showTab)
        panel.findViewById<View>(R.id.td_exit).setOnClickListener { onExit() }
        panel.findViewById<View>(R.id.td_new_trip).setOnClickListener { confirmNewTrip() }
        panel.findViewById<View>(R.id.td_speed_area).setOnClickListener { pickSpeedLimit() }
        panel.findViewById<View>(R.id.td_fuel).setOnClickListener { Routes.open(activity, Destination.Fuel) }
        panel.findViewById<View>(R.id.td_hide).setOnClickListener { setShown(false) }
        showTab.setOnClickListener { setShown(true) }
        Trip.load(activity)
        applyShown(isShown(activity))
    }

    fun onStart() {
        ticks = 0
        panel.removeCallbacks(tick)
        tick.run()
    }

    fun onStop() {
        panel.removeCallbacks(tick)
        Trip.save(activity)
    }

    /** Picture in picture is far too small for the panel. */
    fun onPictureInPicture(active: Boolean) {
        if (active) {
            panel.visibility = View.GONE
            showTab.visibility = View.GONE
        } else {
            applyShown(isShown(activity))
        }
    }

    private fun setShown(shown: Boolean) {
        prefs(activity).edit().putBoolean("panel", shown).apply()
        reserveSpace(activity, settings)
        applyShown(shown)
    }

    private fun applyShown(shown: Boolean) {
        panel.visibility = if (shown) View.VISIBLE else View.GONE
        showTab.visibility = if (shown) View.GONE else View.VISIBLE
    }

    private fun confirmNewTrip() {
        MaterialAlertDialogBuilder(activity, R.style.DeckDialog)
            .setTitle(R.string.td_new_trip_title)
            .setMessage(R.string.td_new_trip_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.td_new_trip) { _, _ ->
                TourDeckOs.host.resetTrip()
                refresh()
            }
            .show()
    }

    private fun pickSpeedLimit() {
        val limits = SpeedAlert.limits(SpeedUnit.current)
        val names = limits.map {
            if (it == 0) activity.getString(R.string.td_off)
            else activity.getString(R.string.td_speed_value, SpeedAlert.shown(it), SpeedUnit.current.label)
        }
        // A limit from the other unit is on no list. Then none is marked, and the panel still shows it.
        val now = limits.indexOf(SpeedAlert.limit(activity))
        MaterialAlertDialogBuilder(activity, R.style.DeckDialog)
            .setTitle(R.string.td_speed_alert_title)
            .setSingleChoiceItems(names.toTypedArray(), now) { dialog, which ->
                SpeedAlert.setLimit(activity, limits[which])
                // Lets the driver hear the sound, and that the volume is up, before setting off.
                if (which != 0) SpeedAlert.beep()
                refresh()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun refresh() {
        if (panel.visibility != View.VISIBLE) return
        val inUnit = SpeedUnit.current
        val now = TourDeckOs.speed?.let(inUnit::of)
        val limit = SpeedAlert.shown(SpeedAlert.limit(activity))
        val tooFast = limit != 0 && now != null && now > limit
        set(speed, now?.toString() ?: activity.getString(R.string.td_no_value))
        speed.setTextColor(color(if (tooFast) OsR.color.os_warning else OsR.color.os_text))
        set(unit, if (limit == 0) activity.getString(R.string.td_set_alert, inUnit.label)
            else activity.getString(R.string.td_limit, inUnit.label, limit))
        unit.setTextColor(color(if (tooFast) OsR.color.os_warning else OsR.color.os_cyan))
        set(trip, distance(Trip.metres))
        set(tripLabel, activity.getString(when {
            Trip.paused -> R.string.td_trip_paused
            Trip.state == TripState.Riding && !TourDeckOs.gpsLive -> R.string.td_trip_no_gps
            else -> R.string.td_trip
        }))
        set(driving, duration(activity, Trip.movingMs))
        set(average, speedText(activity, Trip.average))
        val left = Trip.untilBreakMs
        set(breakIn, if (left <= 0) activity.getString(R.string.td_break_now) else duration(activity, left))
        breakIn.setTextColor(color(if (left <= 0) OsR.color.os_warning else OsR.color.os_text))
        if (ticks++ % 30 == 0) refreshBattery()
    }

    private fun refreshBattery() {
        val state = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 /
            state.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val celsius = (state.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f).roundToInt()
        val charging = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        set(battery, activity.getString(R.string.td_battery_value, level, celsius))
        battery.setTextColor(color(
            if (celsius >= HOT_CELSIUS || (level <= 20 && !charging)) OsR.color.os_warning else OsR.color.os_text))
    }

    // Setting the same text again still costs a layout pass.
    private fun set(view: TextView, text: String) {
        if (view.text.toString() != text) view.text = text
    }

    private fun color(id: Int) = ContextCompat.getColor(activity, id)

    companion object {
        private const val WIDTH_DP = 184
        private const val HOT_CELSIUS = 43

        private fun prefs(context: Context) = context.getSharedPreferences("tourdeck", Context.MODE_PRIVATE)
        private fun widthPx(context: Context) = (WIDTH_DP * context.resources.displayMetrics.density).roundToInt()
        fun isShown(context: Context) = prefs(context).getBoolean("panel", true)

        fun attach(activity: Activity, onExit: () -> Unit) = TourPanel(activity, onExit)

        fun reserveSpace(context: Context, settings: Settings) {
            val width = if (isShown(context)) widthPx(context) else 0
            if (settings.insetRight != width) settings.insetRight = width
        }

        /** The same words as on the dashboard. */
        fun distance(metres: Float): String = rideDistance(metres.toDouble())

        /** [speed] in m/s. */
        fun speedText(context: Context, speed: Float): String =
            context.getString(R.string.td_speed_value, SpeedUnit.current.of(speed), SpeedUnit.current.label)

        fun duration(context: Context, ms: Long): String {
            val minutes = (ms / 60_000).toInt()
            return if (minutes < 60) context.getString(R.string.td_minutes, minutes)
            else context.getString(R.string.td_hours, minutes / 60, minutes % 60)
        }
    }
}
