package app.tourdeck

import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.view.View
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.tourdeck.location.GpsLocationService
import app.tourdeck.os.OdometerState
import app.tourdeck.os.TripState
import app.tourdeck.os.rideDistance
import app.tourdeck.utils.AppLog
import app.tourdeck.utils.ToastUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Past trips on the left, the chosen one's route and stops on the right. */
class TripsActivity : TourScreen() {
    private val store by lazy { TourStore.get(this) }
    private var chosen = 0L
    /** The open trip in the list now. */
    private var shown = 0L
    private var opening: Job? = null
    private companion object { const val STATE_CHOSEN = "chosen" }

    private val trips = RowAdapter<TripRecord>(this) { _, trip ->
        val title = if (trip.id == Trip.id) getString(R.string.td_current_trip) else day(trip.startedAt)
        title to getString(R.string.td_trip_row, TourPanel.distance(trip.metres), TourPanel.duration(this, trip.movingMs))
    }
    private val stops = RowAdapter<TripStop>(this) { i, stop ->
        getString(R.string.td_stop_row, i + 1, time(stop.at), TourPanel.duration(this, stop.ms)) to
            getString(R.string.td_stop_at, TourPanel.distance(stop.metres))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tourdeck_trips)
        chosen = savedInstanceState?.getLong(STATE_CHOSEN) ?: 0L
        findViewById<View>(R.id.td_back).setOnClickListener { finish() }
        findViewById<View>(R.id.td_delete).setOnClickListener { confirmDelete() }
        findViewById<View>(R.id.td_finish).setOnClickListener { confirmEnd(keep = true) }
        findViewById<View>(R.id.td_reset).setOnClickListener { confirmEnd(keep = false) }
        findViewById<View>(R.id.td_pause).setOnClickListener { changeTrip(Trip.state) }
        findViewById<ListView>(R.id.td_trips).apply {
            adapter = trips
            setOnItemClickListener { _, _, position, _ -> open(position) }
        }
        findViewById<ListView>(R.id.td_stops).adapter = stops
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                load()
                // The open trip goes on while it is looked at.
                while (true) {
                    delay(1000)
                    if (Trip.id != shown) load() else showCurrent()
                }
            }
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putLong(STATE_CHOSEN, chosen)
    }

    private suspend fun load() {
        Trip.load(this)
        val none = findViewById<TextView>(R.id.td_none)
        none.setText(R.string.td_no_trips)
        val past = try {
            store.trips()
        } catch (e: SQLiteException) {
            AppLog.e("TripsActivity: cannot read the trips", e)
            none.setText(R.string.td_trips_unreadable)
            emptyList()
        }
        shown = Trip.id
        trips.items = listOfNotNull(Trip.current()) + past
        val empty = trips.items.isEmpty()
        none.visibility = if (empty) View.VISIBLE else View.GONE
        findViewById<View>(R.id.td_content).visibility = if (empty) View.GONE else View.VISIBLE
        if (empty) showButtons(null) else open(trips.items.indexOfFirst { it.id == chosen }.coerceAtLeast(0))
        showOdometer()
    }

    /** Only what changed: the route is not read again every second. */
    private fun showCurrent() {
        showOdometer()
        val now = Trip.current() ?: return
        if (trips.items.firstOrNull() == now) return
        trips.items = listOf(now) + trips.items.drop(1)
        if (chosen == now.id) showNumbers(now)
    }

    private fun showOdometer() {
        val state = Trip.odometer(this)
        val line = if (state == OdometerState.Unavailable) getString(R.string.td_odometer_unreadable)
        else getString(when (state) {
            OdometerState.Restarted -> R.string.td_odometer_restarted
            OdometerState.NotSaved -> R.string.td_odometer_not_saved
            else -> R.string.td_odometer_line
        }, rideDistance(Trip.totalMetres))
        val view = findViewById<TextView>(R.id.td_odometer_line)
        val gap = Recording.gap(this)?.let { getString(R.string.td_trip_gap, day(it.from), day(it.to)) }
        val text = listOfNotNull(line, gap, if (store.damaged) getString(R.string.td_history_damaged) else null).joinToString("\n")
        Recording.onSeen(this)
        if (view.text.toString() != text) view.text = text
    }

    private fun showButtons(trip: TripRecord?) {
        val open = trip != null && trip.id == Trip.id
        fun show(id: Int, yes: Boolean) { findViewById<View>(id).visibility = if (yes) View.VISIBLE else View.GONE }
        show(R.id.td_reset, open)
        show(R.id.td_finish, open)
        show(R.id.td_delete, trip != null && !open)
        // Without an open trip the same button starts one.
        show(R.id.td_pause, open || Trip.state == TripState.Ready)
        findViewById<TextView>(R.id.td_pause).setText(when (Trip.state) {
            TripState.Ready -> R.string.td_start
            TripState.Riding -> R.string.td_pause
            TripState.Paused -> R.string.td_resume
        })
    }

    private fun showNumbers(trip: TripRecord) {
        findViewById<TextView>(R.id.td_trip_when).text =
            getString(R.string.td_trip_when, day(trip.startedAt), day(trip.endedAt))
        findViewById<TextView>(R.id.td_trip_numbers).text = getString(R.string.td_trip_numbers,
            TourPanel.distance(trip.metres), TourPanel.duration(this, trip.movingMs),
            TourPanel.speedText(this, Trip.average(trip.metres, trip.movingMs)))
        val all = TourPanel.duration(this, trip.elapsedMs)
        findViewById<TextView>(R.id.td_trip_more).text =
            if (trip.fastest == null) getString(R.string.td_trip_more_unknown, all)
            else getString(R.string.td_trip_more, all, TourPanel.speedText(this, trip.fastest))
    }

    private fun changeTrip(state: TripState) {
        when (state) {
            TripState.Ready -> { Trip.start(this); chosen = Trip.id }
            TripState.Riding -> Trip.pause(this)
            TripState.Paused -> Trip.resume(this)
        }
        GpsLocationService.onTripChanged(this)
        lifecycleScope.launch { load() }
    }

    private fun open(position: Int) {
        val trip = trips.items[position]
        chosen = trip.id
        trips.selected = position
        showNumbers(trip)
        showButtons(trip)
        opening?.cancel()
        opening = lifecycleScope.launch {
            val route = store.route(trip.id)
            findViewById<RouteView>(R.id.td_route).route = route
            stops.items = route.stops
            findViewById<TextView>(R.id.td_stops_title).text =
                if (route.stops.isEmpty()) getString(R.string.td_no_stops)
                else resources.getQuantityString(R.plurals.td_stops, route.stops.size, route.stops.size)
        }
    }

    private fun confirmDelete() {
        val id = chosen
        MaterialAlertDialogBuilder(this, R.style.DeckDialog)
            .setTitle(R.string.td_delete_trip_title)
            .setMessage(R.string.td_delete_trip_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.td_delete) { _, _ ->
                // Never the open one, whatever happened while the question was on screen.
                if (id != Trip.id) store.deleteTrip(id)
                lifecycleScope.launch { load() }
            }
            .show()
    }

    private fun confirmEnd(keep: Boolean) {
        val short = Trip.metres < Trip.WORTH_KEEPING_M
        MaterialAlertDialogBuilder(this, R.style.DeckDialog)
            .setTitle(if (keep) R.string.td_finish_title else R.string.td_reset_title)
            .setMessage(when {
                !keep -> R.string.td_reset_message
                short -> R.string.td_finish_short
                else -> R.string.td_finish_message
            })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(if (keep) R.string.td_finish else R.string.td_reset) { _, _ ->
                val id = Trip.id
                if (!(if (keep) Trip.reset(this) else Trip.discard(this)))
                    ToastUtils.showToast(this, R.string.td_trip_not_saved, Toast.LENGTH_LONG, force = true)
                else if (keep) chosen = id
                GpsLocationService.onTripChanged(this)
                lifecycleScope.launch { load() }
            }
            .show()
    }
}
