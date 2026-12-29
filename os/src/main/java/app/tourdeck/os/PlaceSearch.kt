package app.tourdeck.os

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What was typed and what was found. It outlives the search page, so closing the page by mistake loses nothing.
 * There is never more than one request: a new letter cancels the one before, so an old answer cannot replace a newer.
 */
internal object PlaceSearch {
    sealed interface Found {
        data object Nothing : Found
        class Problem(val problem: MapProblem) : Found
        class Places(val list: List<Place>) : Found
    }

    /** A pause in typing this long asks for suggestions. */
    const val PAUSE_MS = 400L
    const val FEWEST_LETTERS = 3
    private const val REMEMBERED = 20

    var text by mutableStateOf("")
        private set
    var found by mutableStateOf<Found>(Found.Nothing)
        private set
    var searching by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val answers = object : LinkedHashMap<String, List<Place>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, List<Place>>) = size > REMEMBERED
    }

    fun type(new: String) {
        val same = new.trim() == text.trim()
        text = new
        if (same) return
        cancel()
        if (new.trim().length >= FEWEST_LETTERS) look(PAUSE_MS) else found = Found.Nothing
    }

    /** Now, whatever the length. */
    fun search() {
        cancel()
        if (text.isNotBlank()) look(0)
    }

    fun forget() {
        cancel()
        text = ""
        found = Found.Nothing
        answers.clear()
    }

    private fun cancel() {
        job?.cancel()
        searching = false
    }

    private fun look(pause: Long) {
        val words = text.trim()
        val near = Drive.location?.let { Point(it.latitude, it.longitude) }
        val key = words.lowercase() + near?.let { " %.1f %.1f".format(it.lat, it.lng) }.orEmpty()
        answers[key]?.let {
            found = Found.Places(it)
            return
        }
        job = scope.launch {
            delay(pause)
            searching = true
            found = try {
                Found.Places(MapServices.search(words, near).also { answers[key] = it })
            } catch (e: MapException) {
                Found.Problem(e.problem)
            }
            searching = false
        }
    }
}
