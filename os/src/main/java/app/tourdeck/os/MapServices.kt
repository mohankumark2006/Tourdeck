package app.tourdeck.os

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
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
 * Search by Photon and routes by OSRM, both on OpenStreetMap data. Free public servers without a key: fine for
 * personal use, not for an app with many users. See TOUR_DECK_MAP_PROVIDER_AND_LICENSES.md.
 */
object MapServices {
    /** Farther than this from any road, the route would lead to some other place. */
    const val TOO_FAR_FROM_ROAD = 5_000.0

    class Answer(val code: Int, val body: String)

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

    private suspend fun get(url: String): JSONObject {
        val answer = try {
            fetch(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw MapException(MapProblem.NoInternet, e)
        }
        if (answer.code == 429 || answer.code >= 500) throw MapException(MapProblem.Busy)
        val json = try {
            JSONObject(answer.body)
        } catch (e: JSONException) {
            throw MapException(MapProblem.BadAnswer, e)
        }
        if (answer.code >= 400) throw MapException(
            if (json.optString("code") in listOf("NoRoute", "NoSegment")) MapProblem.NoRoute else MapProblem.BadAnswer
        )
        return json
    }

    suspend fun search(text: String, near: Point?): List<Place> {
        // Two decimals, about 1 km, is enough to rank nearby results first.
        val bias = near?.let { "&lat=%.2f&lon=%.2f".format(Locale.US, it.lat, it.lng) }.orEmpty()
        val found = get("https://photon.komoot.io/api/?limit=8$bias&q=" + URLEncoder.encode(text, "UTF-8"))
            .optJSONArray("features") ?: throw MapException(MapProblem.BadAnswer)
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

    suspend fun route(from: Point, to: Point) = routes(from, to, others = false).first()

    /** The best route first. [others] asks for alternatives too, which often do not exist. */
    suspend fun routes(from: Point, to: Point, others: Boolean = true): List<Route> {
        if (!from.isReal || !to.isReal) throw MapException(MapProblem.NoRoad)
        val answer = get(
            "https://router.project-osrm.org/route/v1/driving/" +
                "${from.lng},${from.lat};${to.lng},${to.lat}?steps=true&overview=false&geometries=geojson" +
                if (others) "&alternatives=2" else ""
        )
        if (answer.optString("code") != "Ok") throw MapException(MapProblem.NoRoute)
        return withContext(Dispatchers.Default) {
            try {
                val list = answer.getJSONArray("routes")
                (0 until list.length()).map { read(list.getJSONObject(it), to) }.ifEmpty { throw MapException(MapProblem.NoRoute) }
            } catch (e: JSONException) {
                throw MapException(MapProblem.BadAnswer, e)
            }
        }.also {
            // The service takes the nearest road, even one in another country.
            if (it.first().short > TOO_FAR_FROM_ROAD || Route.distance(from, it.first().points.first()) > TOO_FAR_FROM_ROAD)
                throw MapException(MapProblem.NoRoad)
        }
    }

    private fun read(route: JSONObject, to: Point): Route {
        val leg = route.getJSONArray("legs").getJSONObject(0)
        val steps = leg.getJSONArray("steps")
        val points = mutableListOf<Point>()
        val turns = mutableListOf<Turn>()
        val starts = DoubleArray(steps.length())
        val seconds = DoubleArray(steps.length())
        var length = 0.0
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            starts[i] = length
            seconds[i] = step.getDouble("duration")
            turn(step, length)?.let(turns::add)
            val line = step.getJSONObject("geometry").getJSONArray("coordinates")
            for (j in 0 until line.length()) {
                val point = line.getJSONArray(j).let { Point(it.getDouble(1), it.getDouble(0)) }
                if (points.isNotEmpty()) {
                    if (points.last() == point) continue
                    length += Route.distance(points.last(), point)
                }
                points += point
            }
        }
        if (points.isEmpty()) throw MapException(MapProblem.BadAnswer)
        val via = leg.optString("summary").split(", ").filter { it.isNotBlank() }.distinct().joinToString(", ")
        return Route(points, turns, starts, seconds, via, Route.distance(points.last(), to))
    }

    private fun turn(step: JSONObject, at: Double): Turn? {
        val move = step.getJSONObject("maneuver")
        val type = move.getString("type")
        val modifier = move.optString("modifier", "straight")
        val road = step.optString("name").ifEmpty { step.optString("ref") }
        val onto = if (road.isEmpty()) "" else " onto $road"
        val side = if ("left" in modifier) "left" else "right"
        val text = when (type) {
            // These need no action from the driver.
            "depart", "new name", "notification", "exit roundabout", "exit rotary" -> return null
            "arrive" -> "Arrive at your destination"
            "roundabout", "rotary" ->
                if (move.has("exit")) "At the roundabout, take exit ${move.getInt("exit")}$onto"
                else "Enter the roundabout"
            "fork" -> if (modifier == "straight") "Keep straight$onto" else "Keep $side$onto"
            "on ramp" -> "Take the ramp$onto"
            "off ramp" -> "Take the exit$onto"
            "merge" -> "Merge$onto"
            else -> when (modifier) {
                "straight" -> "Continue$onto"
                "uturn" -> "Make a U-turn"
                "slight left", "slight right" -> "Bear $side$onto"
                "sharp left", "sharp right" -> "Turn sharp $side$onto"
                else -> "Turn $modifier$onto"
            }
        }
        return Turn(text, modifier, type == "arrive", at)
    }
}
