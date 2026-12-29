package app.tourdeck

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ListView
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Past trips on the left, the chosen one's route and stops on the right. */
class TripsActivity : TourScreen() {
    private val store by lazy { TourStore.get(this) }
    private var chosen = 0L
    private var opening: Job? = null
    private companion object { const val STATE_CHOSEN = "chosen" }

    private val trips = RowAdapter<TripRecord>(this) { _, trip ->
        val title = if (trip.id == Trip.id) getString(R.string.td_current_trip) else day(trip.id)
        title to getString(R.string.td_trip_row, TourPanel.km(this, trip.metres), TourPanel.duration(this, trip.movingMs))
    }
    private val stops = RowAdapter<TripStop>(this) { i, stop ->
        getString(R.string.td_stop_row, i + 1, time(stop.at), TourPanel.duration(this, stop.ms)) to
            getString(R.string.td_stop_at, TourPanel.km(this, stop.metres))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tourdeck_trips)
        chosen = savedInstanceState?.getLong(STATE_CHOSEN) ?: 0L
        findViewById<View>(R.id.td_back).setOnClickListener { finish() }
        findViewById<View>(R.id.td_delete).setOnClickListener { confirmDelete() }
        findViewById<ListView>(R.id.td_trips).apply {
            adapter = trips
            setOnItemClickListener { _, _, position, _ -> open(position) }
        }
        findViewById<ListView>(R.id.td_stops).adapter = stops
        load()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putLong(STATE_CHOSEN, chosen)
    }

    private fun load() {
        lifecycleScope.launch {
            Trip.load(this@TripsActivity)
            trips.items = listOfNotNull(Trip.current()) + store.trips()
            val none = trips.items.isEmpty()
            findViewById<View>(R.id.td_none).visibility = if (none) View.VISIBLE else View.GONE
            findViewById<View>(R.id.td_content).visibility = if (none) View.GONE else View.VISIBLE
            if (none) findViewById<View>(R.id.td_delete).visibility = View.GONE
            else open(trips.items.indexOfFirst { it.id == chosen }.coerceAtLeast(0))
        }
    }

    private fun open(position: Int) {
        val trip = trips.items[position]
        chosen = trip.id
        trips.selected = position
        findViewById<TextView>(R.id.td_trip_when).text = getString(R.string.td_trip_when, day(trip.id), day(trip.endedAt))
        val average = if (trip.movingMs < 10_000) 0 else (trip.metres / trip.movingMs * 3600).toInt()
        findViewById<TextView>(R.id.td_trip_numbers).text = getString(R.string.td_trip_numbers,
            TourPanel.km(this, trip.metres), TourPanel.duration(this, trip.movingMs), average)
        findViewById<View>(R.id.td_delete).visibility = if (trip.id == Trip.id) View.GONE else View.VISIBLE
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
            .setMessage(R.string.td_delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.td_delete) { _, _ -> store.deleteTrip(id); load() }
            .show()
    }
}
