package app.tourdeck.os

import android.content.Context
import android.location.Location
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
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

    fun plan(to: Place) {
        val from = Drive.location
        place = to
        route = null
        if (from == null) {
            phase = Phase.Preview
            message = "Waiting for GPS. Try again in a moment."
            return
        }
        phase = Phase.Loading
        message = ""
        job?.cancel()
        job = scope.launch {
            try {
                route = MapServices.route(Point(from.latitude, from.longitude), to.point)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "No route found. Check your internet connection."
            }
            phase = Phase.Preview
        }
    }

    fun start(context: Context) {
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
    }

    fun stop() {
        job?.cancel()
        Voice.stop()
        phase = Phase.Idle
        route = null
        place = null
        next = null
        message = ""
    }

    fun onLocation(here: Location) {
        val line = route ?: return
        if (phase != Phase.Driving) return
        val point = Point(here.latitude, here.longitude)
        val match = line.match(point, along)
        // Allow for a poor GPS fix before deciding the driver has left the route.
        if (match.offBy > Route.OFF_ROUTE + here.accuracy) {
            if (++offCount >= 3) reroute(point)
            return
        }
        offCount = 0
        message = ""
        along = match.along
        metresLeft = line.metres - along
        secondsLeft = line.secondsLeft(along)
        if (metresLeft < 30) {
            phase = Phase.Arrived
            Voice.say("You have arrived")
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
        if (job?.isActive == true || now - lastReroute < 10_000) return
        lastReroute = now
        message = "Finding a new route"
        job = scope.launch {
            try {
                route = MapServices.route(from, to.point)
                begin()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Off route, no internet. Head back to the marked line."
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
        .setAudioAttributes(attributes).build()

    fun prepare(context: Context) {
        if (speech != null) return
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
        audio?.requestAudioFocus(focus)
        speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "turn")
    }

    fun stop() {
        waiting = null
        speech?.stop()
        release()
    }
}
