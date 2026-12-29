package app.tourdeck.os

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Why there is no answer, in words for the screen. */
enum class MapProblem(val title: String, val detail: String) {
    NoInternet("No connection", "Routes need internet. Check it and try again."),
    Busy("Service is busy", "The route service does not answer now. Try again in a minute."),
    NoRoute("No route", "No road leads from here to this place."),
    NoRoad("No road there", "The nearest road is too far from this place."),
    BadAnswer("No route", "The route service sent no usable answer. Try again.")
}

class MapException(val problem: MapProblem, cause: Throwable? = null) : Exception(problem.title, cause)

/**
 * The way to the servers, and the search by Photon on OpenStreetMap data. A free public server without a key: fine for
 * personal use, not for an app with many users. See TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md. Routes are in Routing.kt.
 */
object MapServices {
    class Answer(val code: Int, val body: String)
    /** An answer that could be read. A [code] from 400 on carries the reason of the server. */
    class Reply(val code: Int, val json: JSONObject)

    /** Tests put their own answers here. */
    internal var fetch: suspend (String) -> Answer = ::download

    internal suspend fun download(url: String): Answer = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        // The services only answer apps that identify themselves.
        connection.setRequestProperty("User-Agent", "TourDeck (Android)")
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        coroutineScope {
            // Reading does not notice a cancelled request by itself. Closing the connection ends it.
            val closer = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { connection.disconnect() }
            }
            try {
                val code = connection.responseCode
                val stream = if (code < 400) connection.inputStream else connection.errorStream
                Answer(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally {
                closer.cancel()
            }
        }
    }

    internal suspend fun ask(url: String): Reply {
        val answer = try {
            fetch(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw MapException(MapProblem.NoInternet, e)
        }
        if (answer.code == 429 || answer.code >= 500) throw MapException(MapProblem.Busy)
        return try {
            Reply(answer.code, JSONObject(answer.body))
        } catch (e: JSONException) {
            throw MapException(MapProblem.BadAnswer, e)
        }
    }

    suspend fun search(text: String, near: Point?): List<Place> {
        // Two decimals, about 1 km, is enough to rank nearby results first.
        val bias = near?.let { "&lat=%.2f&lon=%.2f".format(Locale.US, it.lat, it.lng) }.orEmpty()
        val found = ask("https://photon.komoot.io/api/?limit=8$bias&q=" + URLEncoder.encode(text, "UTF-8"))
            .json.optJSONArray("features") ?: throw MapException(MapProblem.BadAnswer)
        val places = (0 until found.length()).mapNotNull { i -> found.optJSONObject(i)?.let(::place) }
        // The two sides of one bus stop are one place; two petrol stations of one name are not.
        return places.filterIndexed { i, place ->
            places.take(i).none {
                it.name == place.name && it.detail == place.detail && Route.distance(it.point, place.point) < 500
            }
        }
    }

    /** Null for anything without a name or a real position. */
    private fun place(item: JSONObject): Place? {
        val info = item.optJSONObject("properties") ?: return null
        val at = item.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
        val point = Point(at.optDouble(1), at.optDouble(0))
        if (!point.isReal) return null
        fun part(key: String) = info.optString(key).trim()
        val street = listOf(part("housenumber"), part("street")).filter { it.isNotEmpty() }.joinToString(" ")
        val address = listOf(street, part("district"), part("city"), part("state"), part("country"))
            .filter { it.isNotEmpty() }.distinct()
        val name = part("name").ifEmpty { address.firstOrNull() ?: return null }
        return Place(name, address.filter { it != name }.joinToString(", "), point, kind(info))
    }

    /** A bus stop called "Petrol Bunk" sells no petrol, so the list says what each place is. */
    private fun kind(info: JSONObject): String {
        val value = info.optString("osm_value")
        val word = if (value.isEmpty() || value == "yes") info.optString("osm_key") else value
        return when {
            info.optString("osm_key") == "highway" && value !in listOf("bus_stop", "rest_area", "services") -> "Road"
            word == "fuel" -> "Fuel station"
            else -> word.replace('_', ' ').replaceFirstChar(Char::uppercase)
        }
    }
}
