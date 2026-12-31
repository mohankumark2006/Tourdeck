package app.tourdeck.os

import android.content.Context
import android.location.Location
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
    /** Metres of the route that lie behind the rider, for the map. Calmer than the place itself: see [pass]. */
    var passed by mutableDoubleStateOf(0.0)
        private set

    /** The guidance to this place ended with a crash. It is offered once and never starts by itself. */
    var cutOff by mutableStateOf<Place?>(null)
        private set
    private var looked = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var along = 0.0
    private val offRoute = OffRoute()
    private val announcer = Announcer { Voice.say(it) }
    private var app: Context? = null

    val guiding get() = phase == Phase.Driving || guide != null

    /** What routes are made for. The rider's choice, kept for the next time. */
    val profile: TravelProfile get() {
        val offered = Routing.profiles
        return offered.firstOrNull { it.name == DeckSettings.profile.value } ?: offered.first()
    }
    /** The spoken directions are switched off. The screen goes on. */
    val muted get() = DeckSettings.muted.value
    private var lastReroute = 0L
    /** Set while a route is on its way that shall start by itself. */
    private var guide: Context? = null
    private var reroutes = 0
    private var joined = false
    private var farthest = 0.0
    private var joinedAt = 0.0
    /** Below this many m/s the direction of GPS means nothing. */
    private const val HEADING_SPEED = 2f
    /** Metres on a new route before the waiting times start again. A map that is wrong here would ask for ever. */
    private const val SETTLED_M = 500.0
    /** Metres. Fewer ahead are not worth a new picture, and fewer back are only GPS that wanders. */
    private const val STEP_M = 3.0
    private const val BACK_M = 60.0
    /** m/s. Slower than this the rider stands. */
    private const val STANDING = 0.5f
    /** An older position than this is not where a trip starts. */
    private const val USABLE_MS = 120_000L
    /** Milliseconds between questions for a new route. Longer each time, for the free server and the battery. */
    private val WAITS = longArrayOf(10_000, 10_000, 20_000, 40_000, 60_000)

    /** Reads the choices of the rider. */
    fun load(context: Context) {
        app = context.applicationContext
        DeckSettings.load(context)
    }

    fun mute(context: Context, on: Boolean) {
        DeckSettings.muted.choose(context, on)
        if (on) Voice.quiet()
    }

    /** Asks again for the same place. Never by itself: a car route is something else than a motorcycle route. */
    fun travelAs(context: Context, by: TravelProfile) {
        if (by == profile || by !in Routing.profiles) return
        DeckSettings.profile.choose(context, by.name)
        if (phase == Phase.Preview) place?.let(::plan)
    }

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

    /** Once for each process, after [restore]: what Android kept itself needs no question. */
    fun lookForCutOff(context: Context) {
        if (looked) return
        looked = true
        if (phase != Phase.Idle) return
        cutOff = RouteNote.read(context)
        if (cutOff == null) RouteNote.clear(context)
    }

    /** The answer of the rider to [cutOff]. */
    fun goOn(context: Context, yes: Boolean) {
        val to = cutOff ?: return
        cutOff = null
        if (yes) plan(to, context.applicationContext) else RouteNote.clear(context)
    }

    fun plan(to: Place) = plan(to, null)

    /** [guide] starts the guidance as soon as there is a route. */
    private fun plan(to: Place, guide: Context?) {
        // An older request must not answer for the new place.
        job?.cancel()
        Voice.stop()
        this.guide = guide
        cutOff = null
        place = to
        route = null
        routes = emptyList()
        problem = null
        message = ""
        passed = 0.0
        phase = Phase.Loading
        val from = Drive.positionWithin(USABLE_MS)
        waiting = from == null
        if (from == null) return
        job = scope.launch {
            try {
                routes = Routing.routes(
                    RouteRequest(Point(from.latitude, from.longitude), to.point, profile, guide == null, heading(from))
                )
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
        app = context.applicationContext
        announcer.reset()
        Voice.prepare(context)
        begin()
        phase = Phase.Driving
        place?.let { RouteNote.write(context, it) }
        Drive.location?.let { onLocation(it) }
    }

    private fun begin() {
        along = 0.0
        passed = 0.0
        offRoute.reset()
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
        app?.let(RouteNote::clear)
        cutOff = null
        job?.cancel()
        guide = null
        waiting = false
        routes = emptyList()
        problem = null
        toRoute = null
        Voice.stop()
        phase = Phase.Idle
        passed = 0.0
        route = null
        place = null
        next = null
        message = ""
    }

    /** The app was closed on purpose. The process can be a new one that has no screen and has not read anything yet. */
    fun close(context: Context) {
        app = context.applicationContext
        stop()
    }

    /** For tests: as after the end of the process. */
    internal fun forget() {
        val before = app
        app = null
        stop()
        app = before
        looked = false
    }

    fun onLocation(here: Location) {
        if (waiting) {
            place?.let { plan(it, guide) }
            return
        }
        val line = route ?: return
        if (phase != Phase.Driving) return
        val point = Point(here.latitude, here.longitude)
        val heading = heading(here)
        val match = line.match(point, along, heading)
        val beside = match.offBy > Route.OFF_ROUTE + here.accuracy
        if (beside && !joined) {
            // The start can be away from any road, on a car park for example. A new route would begin at the same
            // road again, so ask for one only when the rider moves off in another direction.
            if (farthest == 0.0) farthest = match.offBy + 2 * Route.OFF_ROUTE
            if (match.offBy <= farthest) {
                toRoute = match.offBy
                return
            }
        }
        when (offRoute.next(point, match, here.accuracy, heading, SystemClock.elapsedRealtime())) {
            OffRoute.State.On -> Unit
            // The card keeps the last turn. Nothing is said while it is not clear that it still counts.
            OffRoute.State.Unsure -> return
            OffRoute.State.Off -> return reroute(point, heading)
        }
        if (!joined) {
            joined = true
            joinedAt = match.along
        }
        toRoute = null
        // Back on the line: the answer to a question of before is not needed any more.
        if (job?.isActive == true) job?.cancel()
        message = ""
        along = match.along
        pass(here)
        if (along - joinedAt > SETTLED_M) reroutes = 0
        metresLeft = line.metres - along
        secondsLeft = line.secondsLeft(along)
        if (metresLeft < 30) {
            phase = Phase.Arrived
            app?.let(RouteNote::clear)
            Voice.say(if (line.endsShort) "You have reached the end of the route" else "You have arrived")
            return
        }
        val turn = line.turns.firstOrNull { it.at > along + 5 } ?: return
        next = turn
        toNext = turn.at - along
        announcer.update(line, turn, toNext, if (here.hasSpeed()) here.speed else 0f, SystemClock.elapsedRealtime())
    }

    /** Only fixes that are surely on the line get here, so without GPS and beside the route nothing more is behind the rider. */
    private fun pass(here: Location) {
        if (here.hasSpeed() && here.speed < STANDING) return
        if (along >= passed + STEP_M || along < passed - BACK_M) passed = along
    }

    private fun heading(here: Location) =
        if (here.hasBearing() && here.hasSpeed() && here.speed >= HEADING_SPEED) here.bearing else null

    private fun reroute(from: Point, heading: Float?) {
        val to = place ?: return
        // The rider's choice. The marked line stays, and guidance goes on as soon as they are back on it.
        if (!DeckSettings.reroute.value) {
            message = STAY
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (job?.isActive == true || now - lastReroute < WAITS[reroutes.coerceAtMost(WAITS.size - 1)]) return
        // Not a question without a network: it costs battery, and the next fix after its return asks.
        if (app?.let(::connected) == false) {
            message = NO_INTERNET
            return
        }
        lastReroute = now
        reroutes++
        message = "Finding a new route"
        job = scope.launch {
            try {
                val old = route
                val line = Routing.routes(RouteRequest(from, to.point, old?.profile ?: profile, false, heading)).first()
                routes = listOf(line)
                route = line
                begin()
                announcer.newRoute(SystemClock.elapsedRealtime())
            } catch (e: CancellationException) {
                throw e
            } catch (e: MapException) {
                message = if (e.problem == MapProblem.NoInternet) NO_INTERNET
                    else "No new route yet. Head back to the marked line."
            }
        }
    }

    private const val STAY = "New routes are off in Settings. Head back to the marked line."
    private const val NO_INTERNET = "No internet. Head back to the marked line."

    private fun connected(context: Context) =
        context.getSystemService(ConnectivityManager::class.java).activeNetwork != null
}

/** Speaks directions and lowers the music while talking. */
private object Voice {
    private val main = Handler(Looper.getMainLooper())
    private var speech: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null
    private var audio: AudioManager? = null
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    /** The one that is held. Only the same one can be given back. */
    private var focus: AudioFocusRequest? = null
    /** Always the same, by which Android knows that a second sentence comes from us as well. */
    private val onFocus = AudioManager.OnAudioFocusChangeListener {
        // A call or an alarm takes the sound away: stop in the middle of the sentence.
        if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) quiet()
    }

    /** Lowered or paused, the player itself decides how, and goes on by itself when the voice has ended. */
    private fun ask(over: VoiceOverMusic) = AudioFocusRequest.Builder(
        if (over == VoiceOverMusic.Pause) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
    ).setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener(onFocus).build()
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
                    override fun onDone(id: String?) {
                        release()
                        // That was the last sentence of this route.
                        main.post { if (Nav.phase == Nav.Phase.Arrived) stop() }
                    }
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
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
    }

    fun say(text: String) {
        if (!ready) {
            waiting = text
            return
        }
        if (Nav.muted) return
        // During a call Android says no. The next turn is on the screen all the same.
        val wish = ask(DeckSettings.voiceOverMusic.value)
        if (audio?.requestAudioFocus(wish) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        focus = wish
        // A part of the phone's music volume, which stays as it is.
        val volume = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, DeckSettings.voiceVolume.value / 100f)
        }
        if (speech?.speak(text, TextToSpeech.QUEUE_FLUSH, volume, "turn") == TextToSpeech.SUCCESS) {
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

    fun quiet() {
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
