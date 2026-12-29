package app.tourdeck.os

import android.content.Context
import android.location.Location
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Guides along a route. Fed by the app's GPS, so it keeps going with the screen off. */
object Nav {
    enum class Phase { Idle, Loading, Preview, Driving, Arrived }

    var phase by mutableStateOf(Phase.Idle)
        private set
    var place by mutableStateOf<Place?>(null)
        private set
    var route by mutableStateOf<Route?>(null)
        private set
    /** What the service offers for this trip. Only more than one before the start. */
    var routes by mutableStateOf<List<Route>>(emptyList())
        private set
    /** Why there is no route. */
    var problem by mutableStateOf<MapProblem?>(null)
        private set
    /** The route is worked out as soon as GPS knows where we are. */
    var waiting by mutableStateOf(false)
        private set
    /** Metres to the marked line before the first road of the route is reached, or null once on it. */
    var toRoute by mutableStateOf<Double?>(null)
        private set
    var next by mutableStateOf<Turn?>(null)
        private set
    var toNext by mutableDoubleStateOf(0.0)
        private set
    var metresLeft by mutableDoubleStateOf(0.0)
        private set
    var secondsLeft by mutableDoubleStateOf(0.0)
        private set
    var message by mutableStateOf("")
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var along = 0.0
    private var offCount = 0
    private var lastReroute = 0L
    private var saidEarly: Turn? = null
    private var saidNow: Turn? = null
    /** Set while a route is on its way that shall start by itself. */
    private var guide: Context? = null
    private var reroutes = 0
    private var joined = false
    private var farthest = 0.0
    /** An older position than this is not where a trip starts. */
    private const val USABLE_MS = 120_000L
    /** Milliseconds between questions for a new route. Longer each time, for the free server and the battery. */
    private val WAITS = longArrayOf(10_000, 10_000, 20_000, 40_000, 60_000)

    /** The destination, for Android to keep until the app is closed. It is never written to a file of ours. */
    fun save(): Bundle? {
        val to = place ?: return null
        if (phase == Phase.Idle || phase == Phase.Arrived) return null
        return Bundle().apply {
            putString("name", to.name)
            putString("detail", to.detail)
            putDouble("lat", to.point.lat)
            putDouble("lng", to.point.lng)
            putBoolean("driving", phase == Phase.Driving || guide != null)
        }
    }

    fun restore(context: Context, saved: Bundle?) {
        if (saved == null || phase != Phase.Idle) return
        val to = Place(
            saved.getString("name").orEmpty(), saved.getString("detail").orEmpty(),
            Point(saved.getDouble("lat"), saved.getDouble("lng"))
        )
        plan(to, if (saved.getBoolean("driving")) context.applicationContext else null)
    }

    fun plan(to: Place) = plan(to, null)

    /** [guide] starts the guidance as soon as there is a route. */
    private fun plan(to: Place, guide: Context?) {
        // An older request must not answer for the new place.
        job?.cancel()
        Voice.stop()
        this.guide = guide
        place = to
        route = null
        routes = emptyList()
        problem = null
        message = ""
        phase = Phase.Loading
        val from = Drive.positionWithin(USABLE_MS)
        waiting = from == null
        if (from == null) return
        job = scope.launch {
            try {
                routes = MapServices.routes(Point(from.latitude, from.longitude), to.point, others = guide == null)
                route = routes.first()
            } catch (e: MapException) {
                problem = e.problem
            }
            phase = Phase.Preview
            if (guide != null && route != null) start(guide)
            this@Nav.guide = null
        }
    }

    /** Another one of [routes], before the start. */
    fun choose(other: Route) {
        if (phase == Phase.Preview && other in routes) route = other
    }

    fun start(context: Context) {
        val line = route ?: return
        routes = listOf(line)
        reroutes = 0
        lastReroute = -WAITS.last()
        Voice.prepare(context)
        begin()
        phase = Phase.Driving
        Drive.location?.let { onLocation(it) }
    }

    private fun begin() {
        along = 0.0
        offCount = 0
        saidEarly = null
        saidNow = null
        next = null
        message = ""
        joined = false
        farthest = 0.0
        toRoute = null
        // Not the numbers of the trip before.
        metresLeft = route?.metres ?: 0.0
        secondsLeft = route?.seconds ?: 0.0
    }

    fun stop() {
        job?.cancel()
        guide = null
        waiting = false
        routes = emptyList()
        problem = null
        toRoute = null
        Voice.stop()
        phase = Phase.Idle
        route = null
        place = null
        next = null
        message = ""
    }

    fun onLocation(here: Location) {
        if (waiting) {
            place?.let { plan(it, guide) }
            return
        }
        val line = route ?: return
        if (phase != Phase.Driving) return
        val point = Point(here.latitude, here.longitude)
        val match = line.match(point, along)
        // Allow for a poor GPS fix before deciding the driver has left the route.
        if (match.offBy > Route.OFF_ROUTE + here.accuracy) {
            if (!joined) {
                // The start can be away from any road, on a car park for example. A new route would begin at the same
                // road again, so ask for one only when the rider moves off in another direction.
                if (farthest == 0.0) farthest = match.offBy + 2 * Route.OFF_ROUTE
                if (match.offBy <= farthest) {
                    toRoute = match.offBy
                    return
                }
            }
            if (++offCount >= 3) reroute(point)
            return
        }
        joined = true
        toRoute = null
        offCount = 0
        // Back on the line: the answer to a question of before is not needed any more.
        if (job?.isActive == true) job?.cancel()
        reroutes = 0
        message = ""
        along = match.along
        metresLeft = line.metres - along
        secondsLeft = line.secondsLeft(along)
        if (metresLeft < 30) {
            phase = Phase.Arrived
            Voice.say(if (line.endsShort) "You have reached the end of the route" else "You have arrived")
            return
        }
        val turn = line.turns.firstOrNull { it.at > along + 5 } ?: return
        next = turn
        toNext = turn.at - along
        announce(turn, if (here.hasSpeed()) here.speed else 0f)
    }

    /** Speaks once well ahead and once just before each turn, earlier at higher speed. */
    private fun announce(turn: Turn, speed: Float) {
        val now = maxOf(40f, speed * 5)
        val early = maxOf(250f, speed * 30)
        if (toNext <= now) {
            if (saidNow !== turn) {
                saidNow = turn
                saidEarly = turn
                if (!turn.arrive) Voice.say(turn.text)
            }
        } else if (toNext <= early && saidEarly !== turn) {
            saidEarly = turn
            val distance = distanceText(toNext).replace(" km", " kilometres").replace(" m", " metres")
            // Skip the early call when the turn itself comes only moments later.
            if (toNext > now * 1.5) Voice.say("In $distance, ${turn.text.replaceFirstChar(Char::lowercase)}")
        }
    }

    private fun reroute(from: Point) {
        val to = place ?: return
        val now = SystemClock.elapsedRealtime()
        if (job?.isActive == true || now - lastReroute < WAITS[reroutes.coerceAtMost(WAITS.size - 1)]) return
        lastReroute = now
        reroutes++
        message = "Finding a new route"
        job = scope.launch {
            try {
                val line = MapServices.route(from, to.point)
                routes = listOf(line)
                route = line
                begin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: MapException) {
                message = if (e.problem == MapProblem.NoInternet) "No internet. Head back to the marked line."
                    else "No new route yet. Head back to the marked line."
            }
        }
    }
}

/** Speaks directions and lowers the music while talking. */
private object Voice {
    private var speech: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null
    private var audio: AudioManager? = null
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        // A call or an alarm takes the sound away: stop in the middle of the sentence.
        .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) quiet() }
        .build()
    private var app: Context? = null
    /** One new connection per failure, or a broken speech service would be started for ever. */
    private var retried = false

    fun prepare(context: Context) {
        if (speech != null) return
        app = context.applicationContext
        audio = context.getSystemService(AudioManager::class.java)
        speech = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                speech?.setAudioAttributes(attributes)
                speech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) = release()
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) = release()
                })
                waiting?.let(::say)
            } else {
                // Lets the next route try again.
                speech?.shutdown()
                speech = null
            }
            waiting = null
        }
    }

    private fun release() {
        audio?.abandonAudioFocusRequest(focus)
    }

    fun say(text: String) {
        if (!ready) {
            waiting = text
            return
        }
        Log.d("TourdeckVoice", text)
        // During a call Android says no. The next turn is on the screen all the same.
        if (audio?.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        if (speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "turn") == TextToSpeech.SUCCESS) {
            retried = false
            return
        }
        // The speech service has ended. A new connection says it.
        val context = app
        stop()
        if (retried || context == null) return
        retried = true
        prepare(context)
        waiting = text
    }

    private fun quiet() {
        speech?.stop()
        release()
    }

    /** Lets go of the speech service too; the next route connects to it again. */
    fun stop() {
        quiet()
        waiting = null
        ready = false
        speech?.shutdown()
        speech = null
    }
}
