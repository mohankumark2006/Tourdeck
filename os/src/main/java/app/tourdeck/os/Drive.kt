package app.tourdeck.os

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Live driving numbers for the screens. The trip itself is counted and stored by the app. */
internal object Drive {
    private const val MAX_ERROR_M = 30f
    private const val MOVING_KMH = 3
    private const val ROUGH_BEARING = 30f
    /** An old speed is worse than none, for example inside a tunnel. */
    private const val FRESH_MS = 5000L
    /** A fix that was on its way for longer than this tells where the rider was, not is. */
    private const val OLD_FIX_MS = 10_000L
    /** In m/s. Nothing on the road is faster, so a longer leap is a mistake of the GPS. */
    private const val FASTEST = 110f

    enum class Gps { NotAllowed, Off, Searching, Lost, Live }

    var speedKmh by mutableIntStateOf(0)
        private set
    var metres by mutableFloatStateOf(0f)
        private set
    var movingMs by mutableLongStateOf(0L)
        private set
    var averageKmh by mutableIntStateOf(0)
        private set
    /** Everything ever recorded by this app. Not the odometer of the motorcycle. */
    var totalMetres by mutableDoubleStateOf(0.0)
        private set
    var location by mutableStateOf<Location?>(null)
        private set

    private var allowed by mutableStateOf(true)
    private var enabled by mutableStateOf(true)
    private var fresh by mutableStateOf(false)
    val gps by derivedStateOf {
        when {
            !allowed -> Gps.NotAllowed
            !enabled -> Gps.Off
            fresh -> Gps.Live
            location == null -> Gps.Searching
            else -> Gps.Lost
        }
    }

    private var previous: Location? = null
    private var heading = 0f
    private var lastFixAt = 0L
    private var doubted: Location? = null
    private var filter = SpeedFilter()
    private val main = Handler(Looper.getMainLooper())
    private val stale = Runnable {
        fresh = false
        // Most often a tunnel. But if the GPS service is gone, nothing else would bring it back while driving.
        if (SystemStatus.running) TourDeckOs.host.startDrive()
    }

    /** Reads what the user allows. Called when that may have changed, not over and over. */
    fun check(context: Context) {
        allowed = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        enabled = context.getSystemService(LocationManager::class.java)
            .isProviderEnabled(LocationManager.GPS_PROVIDER)
        // The timer sleeps with the phone.
        if (SystemClock.elapsedRealtime() - lastFixAt >= FRESH_MS) fresh = false
    }

    fun onFix(fix: Location) {
        if (!fix.hasAccuracy() || fix.accuracy > MAX_ERROR_M) return
        val now = SystemClock.elapsedRealtime()
        if (fix.elapsedRealtimeNanos > 0 && now - fix.elapsedRealtimeNanos / 1_000_000 > OLD_FIX_MS) return
        val last = location
        if (last != null && leaps(last, fix, now - lastFixAt)) {
            // One wrong fix is dropped. A second one at the same place means that the rider really is there.
            val before = doubted
            doubted = fix
            if (before == null || leaps(before, fix, 0)) return
        }
        doubted = null
        // The same object is on its way to other parts of the app.
        val here = Location(fix)
        val speed = filter.next(
            if (here.hasSpeed()) here.speed else null, last?.distanceTo(here) ?: 0f,
            here.accuracy + (last?.accuracy ?: 0f), now
        ) ?: speedKmh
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
        lastFixAt = now
        fresh = true
        main.removeCallbacks(stale)
        main.postDelayed(stale, FRESH_MS)
        refreshTrip()
        Nav.onLocation(here)
    }

    private fun leaps(from: Location, to: Location, ms: Long) = ms >= 0 &&
        from.distanceTo(to) > FASTEST * (ms / 1000f).coerceAtLeast(1f) + from.accuracy + to.accuracy

    /** Where the rider is, or was at most [ms] ago. */
    fun positionWithin(ms: Long) = location?.takeIf { SystemClock.elapsedRealtime() - lastFixAt <= ms }

    /** For tests: as if GPS had never been heard. */
    internal fun forget() {
        location = null
        previous = null
        doubted = null
        filter = SpeedFilter()
        lastFixAt = 0L
        speedKmh = 0
        main.removeCallbacks(stale)
        fresh = false
    }

    /** Trips can also be reset or counted while the dashboard is not on screen. */
    fun refreshTrip() {
        val trip = TourDeckOs.host.trip()
        metres = trip.metres
        movingMs = trip.movingMs
        averageKmh = trip.averageKmh
        totalMetres = trip.totalMetres
    }
}
