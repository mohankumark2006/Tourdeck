package app.tourdeck.os

import android.location.Location
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** Live driving numbers for the screens. The trip itself is counted and stored by the app. */
internal object Drive {
    private const val MAX_ERROR_M = 30f
    private const val MOVING_KMH = 3
    private const val ROUGH_BEARING = 30f

    var speedKmh by mutableIntStateOf(0)
        private set
    var metres by mutableFloatStateOf(0f)
        private set
    var movingMs by mutableLongStateOf(0L)
        private set
    var averageKmh by mutableIntStateOf(0)
        private set
    var location by mutableStateOf<Location?>(null)
        private set
    var lastFixAt by mutableLongStateOf(0L)
        private set

    private var previous: Location? = null
    private var heading = 0f

    fun onFix(fix: Location) {
        if (!fix.hasAccuracy() || fix.accuracy > MAX_ERROR_M) return
        // The same object is on its way to other parts of the app.
        val here = Location(fix)
        val speed = if (here.hasSpeed()) (here.speed * 3.6f).roundToInt() else 0
        val from = previous
        if (from == null) {
            previous = here
        } else if (speed > MOVING_KMH) {
            // Work out the direction from movement when GPS has none, or only a rough guess.
            val rough = !here.hasBearing() || here.bearingAccuracyDegrees >= ROUGH_BEARING
            if (!rough) heading = here.bearing
            else if (from.distanceTo(here) > 5f) heading = from.bearingTo(here)
            here.bearing = heading
            previous = here
        }
        speedKmh = speed
        location = here
        lastFixAt = SystemClock.elapsedRealtime()
        refreshTrip()
        Nav.onLocation(here)
    }

    /** Trips can also be reset or counted while the dashboard is not on screen. */
    fun refreshTrip() {
        val trip = TourDeckOs.host.trip()
        metres = trip.metres
        movingMs = trip.movingMs
        averageKmh = trip.averageKmh
    }
}
