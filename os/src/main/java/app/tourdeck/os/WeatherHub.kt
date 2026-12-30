package app.tourdeck.os

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The weather of the app. Works only while the dashboard is on screen, as the service demands and the battery likes. */
internal object WeatherHub : WeatherSource {
    private const val LOOK_MS = 60_000L
    private const val LOOK_FOR_PLACE_MS = 10_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var repository: WeatherRepository? = null
    private var owner: Any? = null
    private var job: Job? = null

    /** The card or the page is there. Without both nobody would see the answer, so nothing is asked. */
    var looked by mutableStateOf(true)

    override val now: Weather get() = repository?.state ?: Weather.Loading
    override val busy: Boolean get() = repository?.asking == true

    private fun repository(app: Context) = repository ?: WeatherRepository(
        MetNorway, WeatherFile(app), { Nearby.find(app, ::lookAgain) }, MapServices::town, { SystemStatus.net != SystemStatus.Net.None },
        every = { DeckSettings.weatherEvery.value.minutes * 60_000L }
    ).also { repository = it }

    /** After [SystemStatus.start], which knows the connection. */
    fun start(from: Context) {
        owner = from
        if (job != null) return
        val weather = repository(from.applicationContext)
        job = scope.launch {
            launch {
                while (true) {
                    if (looked) weather.check()
                    // Mostly this only looks at the clock.
                    val waits = weather.state == Weather.Unavailable(WeatherProblem.NoPlace)
                    delay(if (waits) LOOK_FOR_PLACE_MS else LOOK_MS)
                }
            }
            launch {
                snapshotFlow { SystemStatus.net != SystemStatus.Net.None && SystemStatus.online }.drop(1)
                    .collect { online -> if (looked) weather.check(netBack = online) }
            }
            launch { snapshotFlow { Drive.gps to looked }.drop(1).collect { if (looked) weather.check() } }
        }
    }

    fun stop(from: Context) {
        if (owner !== from) return
        owner = null
        job?.cancel()
        job = null
        Nearby.stop()
    }

    private fun lookAgain() {
        val weather = repository ?: return
        if (job != null && looked) scope.launch { weather.check() }
    }

    override fun refresh() {
        val weather = repository ?: return
        if (job != null && looked) scope.launch { weather.check(byHand = true) }
    }
}

/**
 * A place that is good enough for weather. It comes from the dashboard's own GPS, or from what Android remembers. Only
 * when there is neither, Android is asked once for a rough place from the network. This never turns on GPS.
 */
internal object Nearby {
    private const val GOOD_MS = 30 * 60_000L
    private const val ASK_GAP_MS = 5 * 60_000L
    private var askedAt: Long? = null
    private var asking: CancellationSignal? = null
    private var rough: Location? = null

    /** What is known now. [onFound] follows if the network finds a place later. */
    fun find(context: Context, onFound: () -> Unit): Whereabouts {
        val fine = Access.has(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!fine && !Access.has(context, Manifest.permission.ACCESS_COARSE_LOCATION))
            return Whereabouts.Unknown(WeatherProblem.NotAllowed)
        val manager = context.getSystemService(LocationManager::class.java)
        if (!LocationManagerCompat.isLocationEnabled(manager)) return Whereabouts.Unknown(WeatherProblem.LocationOff)
        val place = Drive.positionWithin(GOOD_MS) ?: remembered(manager, fine)
        if (place != null) return Whereabouts.At(Point(place.latitude, place.longitude))
        ask(context, manager, onFound)
        return Whereabouts.Unknown(WeatherProblem.NoPlace)
    }

    /** Nobody is looking any more. */
    fun stop() {
        asking?.cancel()
        asking = null
    }

    private fun remembered(manager: LocationManager, fine: Boolean): Location? = buildList {
        add(LocationManager.NETWORK_PROVIDER)
        if (fine) add(LocationManager.GPS_PROVIDER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
    }.mapNotNull {
        try {
            manager.getLastKnownLocation(it)
        } catch (e: SecurityException) {
            // Taken away a moment ago.
            null
        } catch (e: IllegalArgumentException) {
            // This phone has no such source.
            null
        }
    }.plus(listOfNotNull(rough)).filter { age(it) <= GOOD_MS }.minByOrNull(::age)

    private fun age(fix: Location) = SystemClock.elapsedRealtime() - fix.elapsedRealtimeNanos / 1_000_000

    private fun ask(context: Context, manager: LocationManager, onFound: () -> Unit) {
        val time = SystemClock.elapsedRealtime()
        if (asking != null || askedAt?.let { time - it in 0 until ASK_GAP_MS } == true) return
        if (!LocationManagerCompat.hasProvider(manager, LocationManager.NETWORK_PROVIDER)) return
        askedAt = time
        val stop = CancellationSignal()
        asking = stop
        try {
            // Android gives up by itself after half a minute.
            LocationManagerCompat.getCurrentLocation(
                manager, LocationManager.NETWORK_PROVIDER, stop, ContextCompat.getMainExecutor(context)
            ) {
                if (asking === stop) asking = null
                if (it != null) {
                    rough = it
                    onFound()
                }
            }
        } catch (e: SecurityException) {
            asking = null
        }
    }

    /** For tests: as if Android had never been asked. */
    internal fun forget() {
        stop()
        askedAt = null
        rough = null
    }
}
