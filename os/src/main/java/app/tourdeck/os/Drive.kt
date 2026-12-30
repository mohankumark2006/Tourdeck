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
    /**
     * A speed goes stale before a place does. GPS reports once a second, so this forgives two late or missing reports;
     * in the time of more of them a motorcycle can brake from any speed to a stop.
     */
    private const val SPEED_FRESH_MS = 3500L
    /** A fix that was on its way for longer than this tells where the rider was, not is. */
    private const val OLD_FIX_MS = 10_000L
    /** In m/s. Nothing on the road is faster, so a longer leap is a mistake of the GPS. */
    private const val FASTEST = 110f

    /** [Weak]: GPS reports, but too roughly to say where the rider is. */
    enum class Gps { NotAllowed, Off, Searching, Weak, Lost, Live }

    private var believed by mutableFloatStateOf(0f)
    private var speedFresh by mutableStateOf(false)
    /** The speed right now in m/s, or null when nobody knows it. The one speed of the app; [SpeedUnit] makes a number of it. */
    val speed: Float? get() = if (allowed && enabled && speedFresh) believed else null
    /** The last known speed, for the map, which stays as it was while the signal is gone. */
    val speedKmh by derivedStateOf { SpeedUnit.Kmh.of(believed) }
    var metres by mutableFloatStateOf(0f)
        private set
    var movingMs by mutableLongStateOf(0L)
        private set
    var averageKmh by mutableIntStateOf(0)
        private set
    /** Everything ever recorded by this app. Not the odometer of the motorcycle. */
    var totalMetres by mutableDoubleStateOf(0.0)
        private set
    var trip by mutableStateOf(TripState.Ready)
        private set
    var odometer by mutableStateOf(OdometerState.Ok)
        private set
    /** A part of the trip is missing. */
    var gap by mutableStateOf(false)
        private set
    var location by mutableStateOf<Location?>(null)
        private set

    private var allowed by mutableStateOf(true)
    private var enabled by mutableStateOf(true)
    private var fresh by mutableStateOf(false)
    private var weak by mutableStateOf(false)
    val gps by derivedStateOf {
        when {
            !allowed -> Gps.NotAllowed
            !enabled -> Gps.Off
            fresh -> Gps.Live
            weak -> Gps.Weak
            location == null -> Gps.Searching
            else -> Gps.Lost
        }
    }

    private var previous: Location? = null
    private var heading = 0f
    private var lastFixAt = 0L
    private var doubted: Location? = null
    private var filter = SpeedFilter()
    /** Where [filter] last believed a speed, and when that was measured. */
    private var speedFrom: Location? = null
    private var speedAt = 0L
    private var measuredAt = 0L
    private val main = Handler(Looper.getMainLooper())
    private val stale = Runnable {
        fresh = false
        // Most often a tunnel. But if the GPS service is gone, nothing else would bring it back while driving.
        if (SystemStatus.running) TourDeckOs.host.startDrive()
    }

    private val speedStale = Runnable { speedFresh = false }
    private val weakOver = Runnable { weak = false }

    /** Reads what the user allows. Called when that may have changed, not over and over. */
    fun check(context: Context) {
        allowed = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        enabled = context.getSystemService(LocationManager::class.java)
            .isProviderEnabled(LocationManager.GPS_PROVIDER)
        // The timer sleeps with the phone.
        val now = SystemClock.elapsedRealtime()
        if (now - lastFixAt >= FRESH_MS) fresh = false
        if (now - speedAt >= SPEED_FRESH_MS) speedFresh = false
    }

    fun onFix(fix: Location) {
        val now = SystemClock.elapsedRealtime()
        val dated = fix.elapsedRealtimeNanos > 0
        val at = if (dated) minOf(fix.elapsedRealtimeNanos / 1_000_000, now) else now
        if (now - at > OLD_FIX_MS) return
        // Late ones, and the same one again.
        if (dated && at <= measuredAt) return
        measuredAt = at
        if (!fix.hasAccuracy() || fix.accuracy > MAX_ERROR_M) {
            weak = true
            main.removeCallbacks(weakOver)
            main.postDelayed(weakOver, FRESH_MS)
            // The place is too rough. The speed is measured in another way and can still be good, if GPS vouches for it.
            val error = speedError(fix)
            if (error != null && fix.hasSpeed() && SpeedFilter.usable(fix.speed, error)) {
                filter.next(fix.speed, 0f, Float.MAX_VALUE, at, error)?.let { believe(it, at, now) }
                speedFrom = null
            }
            return
        }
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
        val start = speedFrom
        filter.next(
            if (here.hasSpeed()) here.speed else null, start?.distanceTo(here) ?: 0f,
            if (start == null) Float.MAX_VALUE else here.accuracy + start.accuracy, at, speedError(here)
        )?.let { believe(it, at, now) }
        if (filter.at == at || start == null) speedFrom = here
        val speed = speedKmh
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
        location = here
        lastFixAt = now
        fresh = true
        weak = false
        main.removeCallbacks(stale)
        main.postDelayed(stale, FRESH_MS)
        refreshTrip()
        Nav.onLocation(here)
    }

    private fun believe(speed: Float, at: Long, now: Long) {
        believed = speed
        speedAt = at
        val left = SPEED_FRESH_MS - (now - at)
        speedFresh = left > 0
        main.removeCallbacks(speedStale)
        if (left > 0) main.postDelayed(speedStale, left)
    }

    /** Null, or a zero that some receivers send, means that GPS does not say. */
    private fun speedError(fix: Location) =
        if (fix.hasSpeedAccuracy()) fix.speedAccuracyMetersPerSecond.takeIf { it > 0f } else null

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
        speedFrom = null
        speedAt = 0L
        measuredAt = 0L
        believed = 0f
        listOf(stale, speedStale, weakOver).forEach(main::removeCallbacks)
        fresh = false
        speedFresh = false
        weak = false
    }

    /** Trips can also be reset or counted while the dashboard is not on screen. */
    fun refreshTrip() {
        val now = TourDeckOs.host.trip()
        metres = now.metres
        movingMs = now.movingMs
        averageKmh = now.averageKmh
        totalMetres = now.totalMetres
        trip = now.state
        odometer = now.odometer
        gap = now.gap
    }
}
