package app.tourdeck

import android.content.Context
import android.location.Location
import android.os.SystemClock
import app.tourdeck.os.OdometerState
import app.tourdeck.os.SpeedUnit
import app.tourdeck.os.TripState
import app.tourdeck.utils.AppLog
import kotlin.math.roundToInt

/**
 * The one trip meter and the one software odometer. Every screen reads them here and nobody else counts. Fed by the
 * only GPS subscription. Main thread only.
 */
object Trip {
    private const val FRESH_MS = 5_000L
    private const val REST_MS = 10 * 60_000L
    private const val BREAK_AFTER_MS = 2 * 60 * 60_000L
    private const val POINT_GAP_M = 50f
    private const val STOP_MS = 5 * 60_000L
    private const val STOP_RADIUS_M = 500f
    private const val RETRY_MS = 30_000L
    /** Shorter trips are not kept in the history. The odometer has them all the same. */
    const val WORTH_KEEPING_M = 500f

    /** Exactly what is stored, so nothing can be counted and then forgotten. */
    private var ride = Ride()
    private var newestId = 0L
    private var loaded = false
    private var retryAt = 0L
    private var distance = RideDistance()

    private var sinceBreakMs = 0L
    private var lastMovedAt = 0L
    private var speed = 0
    private var lastFixAt = 0L
    private var steps = 0
    private var unsaved = false
    private var lastFix: Location? = null

    /** The name of this trip, or 0 before it began. */
    val id: Long get() = ride.id
    val metres: Float get() = ride.metres.toFloat()
    val movingMs: Long get() = ride.movingMs
    val paused: Boolean get() = ride.paused
    val state: TripState
        get() = if (ride.id == 0L) TripState.Ready else if (ride.paused) TripState.Paused else TripState.Riding

    /** The software odometer: every metre any trip counted. A new trip or an emptied history does not change it. */
    val totalMetres: Double get() = ride.total

    fun odometer(context: Context): OdometerState = when {
        !loaded -> OdometerState.Unavailable
        TourStore.get(context).failing -> OdometerState.NotSaved
        ride.restarted -> OdometerState.Restarted
        else -> OdometerState.Ok
    }

    /** As the trip counts it. What the rider sees is [app.tourdeck.os.TourDeckOs.speed]. Null while GPS has nothing recent. */
    val speedKmh: Int?
        get() = if (lastFixAt != 0L && SystemClock.elapsedRealtime() - lastFixAt <= FRESH_MS) speed else null

    /** In m/s. */
    val average: Float get() = average(metres, movingMs)
    val averageKmh: Int get() = SpeedUnit.Kmh.of(average)

    /** In m/s. The first seconds would only give a wild number. */
    fun average(metres: Float, movingMs: Long) = if (movingMs < 10_000) 0f else metres / (movingMs / 1000f)

    /** Driving time left before a break is due. Zero or less means it is due now. */
    val untilBreakMs: Long get() = BREAK_AFTER_MS - sinceBreakMs

    /**
     * Reads the stored trip, once. Without its storage the trip still counts, and what was counted until then is added
     * when the storage can be read again.
     */
    fun load(context: Context) {
        if (loaded || SystemClock.elapsedRealtime() < retryAt) return
        val store = TourStore.get(context)
        val copy = RideCopy.read(context)
        val stored = store.open()
        val found = when {
            stored == null -> copy?.takeIf { it.total != null }?.ride
            // The copy is ahead only when the phone lost power before the database reached the disk.
            stored.ride != null && (copy?.total ?: 0.0) <= stored.ride.total -> stored.ride
            copy?.total != null -> copy.ride
            // From before there was an odometer: what was ridden until then.
            copy != null -> copy.ride.copy(total = copy.ride.metres + stored.sumWithout(copy.ride.id))
            else -> Ride(total = stored.sumWithout(0L), restarted = store.damaged)
        }
        if (found == null) {
            retryAt = SystemClock.elapsedRealtime() + RETRY_MS
            return
        }
        val before = ride
        loaded = true
        newestId = maxOf(stored?.newestId ?: 0L, found.id)
        ride = if (before.id == 0L) found else found.copy(
            id = if (found.id == 0L) before.id else found.id,
            startedAt = if (found.id == 0L) before.startedAt else found.startedAt,
            total = found.total + before.total, metres = found.metres + before.metres,
            movingMs = found.movingMs + before.movingMs, movedAt = before.movedAt,
            fastest = if (found.id == 0L) before.fastest else found.fastest?.let { maxOf(it, before.fastest ?: 0f) },
        )
        if (ride.id == 0L || ride.paused) Recording.missesNothing()
        AppLog.i("Trip: loaded, state $state")
    }

    /** The trip being driven, in the same form as past ones. */
    fun current(): TripRecord? = if (ride.id == 0L) null else ride.record()

    /** A trip also begins by itself with the first move, so a forgotten tap loses nothing. */
    fun start(context: Context) {
        load(context)
        if (ride.id != 0L) return
        begin(System.currentTimeMillis())
        save(context)
    }

    /** Paused: GPS goes on for the dial and the map while they can be seen, but neither the trip nor the odometer counts until [resume]. */
    fun pause(context: Context) = setPaused(context, true)
    fun resume(context: Context) = setPaused(context, false)

    private fun setPaused(context: Context, paused: Boolean) {
        load(context)
        if (ride.id == 0L || ride.paused == paused) return
        ride = ride.copy(paused = paused)
        Recording.missesNothing()
        // The way from where it was paused was not ridden on this trip.
        distance = RideDistance()
        if (!paused && lastMovedAt != 0L && SystemClock.elapsedRealtime() - lastMovedAt >= REST_MS) sinceBreakMs = 0L
        save(context)
    }

    /**
     * Ends this trip, keeping it in the history unless it went nowhere, and starts from zero. False when it could not
     * be stored: then the trip stays open and nothing is lost.
     */
    fun reset(context: Context): Boolean = end(context, metres >= WORTH_KEEPING_M)

    /** Ends this trip without keeping it. The odometer stays. */
    fun discard(context: Context): Boolean = end(context, false)

    private fun end(context: Context, keep: Boolean): Boolean {
        load(context)
        val next = Ride(total = ride.total, restarted = ride.restarted)
        if (ride.id != 0L) {
            if (!loaded || !TourStore.get(context).endTrip(ride.record(), keep, next)) return false
        }
        ride = next
        distance = RideDistance()
        sinceBreakMs = 0L
        unsaved = false
        lastFix = null
        if (loaded) RideCopy.write(context, ride)
        return true
    }

    fun save(context: Context) {
        // Without having read what is stored, writing would destroy it.
        if (!loaded) return
        unsaved = false
        TourStore.get(context).saveRide(ride)
        RideCopy.write(context, ride)
    }

    /** True when this fix added to the trip. */
    fun onLocation(context: Context, here: Location): Boolean {
        load(context)
        if (ride.paused) return false
        val now = SystemClock.elapsedRealtime()
        val step = distance.next(here, now) ?: return false
        if (loaded) Recording.onPlace(context, ride, here)
        speed = if (here.hasSpeed()) (here.speed * 3.6f).roundToInt() else 0
        lastFixAt = now
        if (step.metres <= 0f) {
            if (lastMovedAt != 0L && now - lastMovedAt >= REST_MS) sinceBreakMs = 0L
            if (unsaved) save(context)
            return false
        }
        if (ride.id == 0L) begin(here.time)
        ride = ride.copy(
            total = ride.total + step.metres, metres = ride.metres + step.metres, movingMs = ride.movingMs + step.ms,
            movedAt = maxOf(here.time, ride.startedAt),
        )
        sinceBreakMs += step.ms
        lastMovedAt = now
        unsaved = true
        record(context, here)
        if (++steps % 10 == 0) save(context)
        return true
    }

    /**
     * The speed that is on the dial, in m/s, for a fix that added to the trip. A trip begun before batch 10 has no highest
     * speed and gets none: what was faster before the update is not known.
     */
    fun onSpeed(speed: Float) {
        if (speed > (ride.fastest ?: return)) ride = ride.copy(fastest = speed)
    }

    private fun begin(at: Long) {
        // The clock can be set back. Two trips must never share a name.
        newestId = maxOf(at, newestId + 1)
        ride = ride.copy(id = newestId, startedAt = at, movedAt = at, fastest = 0f)
    }

    /** Adds to the route, and stores the trip with it. Staying near one place for a while before moving on was a stop. */
    private fun record(context: Context, here: Location) {
        val at = here.time
        val last = lastFix ?: ride.point()
        var stop: TripStop? = null
        if (last != null) {
            val away = last.distanceTo(here)
            if (away < POINT_GAP_M) return
            if (at - ride.pointAt >= STOP_MS && away < STOP_RADIUS_M) {
                stop = TripStop(ride.pointAt, at - ride.pointAt, metres, last.latitude, last.longitude)
            }
        }
        lastFix = Location(here)
        ride = ride.copy(pointAt = at, lat = here.latitude, lon = here.longitude)
        if (loaded) TourStore.get(context).addPoint(ride, stop)
    }

    /** For tests: as after the end of the process. */
    internal fun forget() {
        ride = Ride()
        newestId = 0L
        loaded = false
        retryAt = 0L
        distance = RideDistance()
        sinceBreakMs = 0L
        lastMovedAt = 0L
        speed = 0
        lastFixAt = 0L
        steps = 0
        unsaved = false
        lastFix = null
        Recording.forget()
    }
}
