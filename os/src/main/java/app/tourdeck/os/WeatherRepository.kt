package app.tourdeck.os

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt
import kotlin.random.Random

/** Where the phone is, or why that is not known. */
sealed interface Whereabouts {
    class At(val point: Point) : Whereabouts
    class Unknown(val problem: WeatherProblem) : Whereabouts
}

/**
 * Decides when to ask, keeps the last answer and says what may be shown. The rules and the reasons for the numbers are
 * in TOUR_DECK_WEATHER.md. Main thread only.
 */
internal class WeatherRepository(
    private val provider: WeatherProvider,
    private val store: WeatherStore,
    private val find: suspend () -> Whereabouts,
    private val town: suspend (Point) -> String?,
    private val connected: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
    /** Phones that were started together must not ask together. */
    private val spread: () -> Long = { Random.nextLong(SPREAD_MS) },
    /** The rider's choice, never shorter than what the service allows. */
    private val every: () -> Long = { REFRESH_MS }
) {
    var state by mutableStateOf<Weather>(Weather.Loading)
        private set
    /** A question to the service is on its way. */
    var asking by mutableStateOf(false)
        private set

    private var checking = false
    private var loaded = false
    private var kept: KeptWeather? = null
    /** No place or no internet: found out anew by every check. */
    private var obstacle: WeatherProblem? = null
    /** What went wrong with the last question, until one goes well. */
    private var problem: WeatherProblem? = null
    private var failures = 0
    /** Not before this, after a failure. */
    private var retryAt = 0L
    private var pausedUntil = 0L
    private var lastAsked = 0L

    /**
     * Called often; asks the service rarely. [byHand] skips the wait after a failure, [netBack] says that the internet
     * has just returned. While one check runs, another does nothing.
     */
    suspend fun check(byHand: Boolean = false, netBack: Boolean = false) {
        if (checking) return
        checking = true
        try {
            if (!loaded) {
                kept = store.read()
                pausedUntil = store.pausedUntil()
                loaded = true
                publish(null)
            }
            val where = find()
            val point = (where as? Whereabouts.At)?.let { rounded(it.point) }
            obstacle = when {
                where is Whereabouts.Unknown -> where.problem
                !connected() -> WeatherProblem.NoInternet
                else -> null
            }
            // What we have may have grown old since the last look, and the question can take a while.
            publish(point)
            if (point != null && obstacle == null && due(point, byHand || netBack)) {
                ask(point)
                publish(point)
            }
        } finally {
            checking = false
        }
    }

    private fun due(point: Point, impatient: Boolean): Boolean {
        val time = now()
        // A clock that was set back must not stop the weather for days.
        if (time < pausedUntil && pausedUntil - time < LONGEST_PAUSE_MS) return false
        if (time < retryAt && retryAt - time <= BACKOFF_MS.last() && !impatient) return false
        val sinceAsked = time - lastAsked
        if (sinceAsked in 0 until SHORTEST_GAP_MS) return false
        val have = kept ?: return true
        if (have.checkedAt > time + 60_000) return true
        if (Route.distance(have.point, point) >= MOVED_M) return sinceAsked !in 0 until MOVED_GAP_MS || problem != null
        return time >= have.dueAt
    }

    private suspend fun ask(point: Point) {
        val have = kept
        lastAsked = now()
        asking = true
        try {
            val answer = provider.ask(point, have?.stamp?.takeIf { have.point == point })
            val time = now()
            val due = maxOf(answer.goodUntil ?: 0, time + every().coerceIn(REFRESH_MS, LONGEST_REFRESH_MS)).coerceAtMost(time + LONGEST_REFRESH_MS) + spread()
            val place = if (have != null && have.place != null && Route.distance(have.point, point) < SAME_TOWN_M) have.place
                else name(point)
            kept = when (answer) {
                is WeatherProvider.Answer.New ->
                    KeptWeather(answer.forecast, point, place, time, due, answer.stamp, provider.credit)
                is WeatherProvider.Answer.Same ->
                    have?.copy(place = place, checkedAt = time, dueAt = due) ?: throw WeatherException(WeatherProblem.BadAnswer)
            }.also { store.write(it) }
            problem = null
            failures = 0
            retryAt = 0
        } catch (e: WeatherException) {
            problem = e.problem
            retryAt = now() + BACKOFF_MS[failures.coerceAtMost(BACKOFF_MS.lastIndex)]
            failures++
            if (e.pauseMs > 0) {
                pausedUntil = now() + e.pauseMs
                store.pause(pausedUntil)
            }
        } finally {
            asking = false
        }
    }

    /** The weather is worth showing without the name of the town. */
    private suspend fun name(point: Point) = try {
        town(point)
    } catch (e: CancellationException) {
        throw e
    } catch (e: MapException) {
        null
    }

    private fun publish(here: Point?) {
        val time = now()
        val have = kept?.takeIf {
            time - it.checkedAt in -60_000..KEEP_MS && (here == null || Route.distance(it.point, here) < ELSEWHERE_M)
        }
        val hours = have?.forecast?.hours.orEmpty()
        val hour = hours.lastOrNull { time >= it.at && time < it.end }
        val why = obstacle ?: problem
        state = when {
            have != null && hour != null -> Weather.Report(
                hour, hours.filter { it.at > hour.at && it.at < time + AHEAD_MS }, have.place, have.checkedAt,
                why == null && time - have.checkedAt <= LIVE_MS, have.credit, why
            )
            why != null -> Weather.Unavailable(why)
            // The answer has no hour for the clock of this phone.
            have != null -> Weather.Unavailable(WeatherProblem.BadAnswer)
            else -> Weather.Loading
        }
    }

    companion object {
        /** Two decimals are about 1 km. The forecast is made for squares of 9 km. */
        fun rounded(point: Point) = Point((point.lat * 100).roundToInt() / 100.0, (point.lng * 100).roundToInt() / 100.0)

        private const val MINUTE = 60_000L
        const val REFRESH_MS = 30 * MINUTE
        const val LONGEST_REFRESH_MS = 60 * MINUTE
        const val SPREAD_MS = 5 * MINUTE
        /** So far away the forecast is another one, and at most this often. */
        const val MOVED_M = 10_000.0
        const val MOVED_GAP_MS = 10 * MINUTE
        const val SAME_TOWN_M = 2_000.0
        /** Between any two questions, whoever is impatient. */
        const val SHORTEST_GAP_MS = 10_000L
        /** Older than this it is no longer called live… */
        const val LIVE_MS = 70 * MINUTE
        /** …and older than this, or farther away, it is no longer shown. */
        const val KEEP_MS = 6 * 60 * MINUTE
        const val ELSEWHERE_M = 30_000.0
        const val AHEAD_MS = 48 * 60 * MINUTE
        const val LONGEST_PAUSE_MS = 24 * 60 * MINUTE
        val BACKOFF_MS = listOf(1 * MINUTE, 2 * MINUTE, 5 * MINUTE, 15 * MINUTE, 30 * MINUTE)
    }
}
