package app.tourdeck.os

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

data class Point(val lat: Double, val lng: Double)

data class Place(val name: String, val detail: String, val point: Point)

/** One instruction. [at] is its distance from the start of the route, in metres. */
data class Turn(val text: String, val modifier: String, val arrive: Boolean, val at: Double)

class Route(
    val points: List<Point>,
    val turns: List<Turn>,
    private val legStarts: DoubleArray,
    private val legSeconds: DoubleArray
) {
    /** Distance from the start to each point. */
    private val along = DoubleArray(points.size)
    val metres get() = along.last()
    val seconds get() = legSeconds.sum()

    init {
        for (i in 1 until points.size) along[i] = along[i - 1] + distance(points[i - 1], points[i])
    }

    class Match(val along: Double, val offBy: Double)

    /** Finds where [here] is on the route, preferring the stretch just ahead of [from]. */
    fun match(here: Point, from: Double): Match {
        val near = nearest(here, from - 100, from + 1500)
        return if (near != null && near.offBy <= OFF_ROUTE) near
        else nearest(here, 0.0, metres) ?: Match(from, Double.MAX_VALUE)
    }

    private fun nearest(here: Point, low: Double, high: Double): Match? {
        var best: Match? = null
        val kx = 111_320 * cos(Math.toRadians(here.lat))
        for (i in 1 until points.size) {
            if (along[i] < low) continue
            if (along[i - 1] > high) break
            val ax = (points[i - 1].lng - here.lng) * kx
            val ay = (points[i - 1].lat - here.lat) * 111_320
            val dx = (points[i].lng - here.lng) * kx - ax
            val dy = (points[i].lat - here.lat) * 111_320 - ay
            val length = dx * dx + dy * dy
            val t = if (length == 0.0) 0.0 else (-(ax * dx + ay * dy) / length).coerceIn(0.0, 1.0)
            val off = hypot(ax + t * dx, ay + t * dy)
            if (best == null || off < best.offBy) best = Match(along[i - 1] + t * (along[i] - along[i - 1]), off)
        }
        return best
    }

    fun secondsLeft(from: Double): Double {
        var left = 0.0
        for (i in legStarts.indices) {
            val end = if (i + 1 < legStarts.size) legStarts[i + 1] else metres
            val length = end - legStarts[i]
            if (end <= from || length <= 0) continue
            left += legSeconds[i] * ((end - maxOf(from, legStarts[i])) / length)
        }
        return left
    }

    companion object {
        const val OFF_ROUTE = 50.0

        fun distance(a: Point, b: Point) = hypot(
            (a.lng - b.lng) * 111_320 * cos(Math.toRadians((a.lat + b.lat) / 2)), (a.lat - b.lat) * 111_320
        )
    }
}

fun distanceText(metres: Double) = when {
    metres < 1000 -> "${(metres / 10).roundToInt() * 10} m"
    metres < 10_000 -> "%.1f km".format(metres / 1000)
    else -> "${(metres / 1000).roundToInt()} km"
}

fun durationText(seconds: Double): String {
    val minutes = (seconds / 60).roundToInt().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}

/** Free public services: fine for personal use, not for an app with many users. */
object MapServices {
    private suspend fun get(url: String): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        // The routing service only answers apps that identify themselves.
        connection.setRequestProperty("User-Agent", "TouringDashboard/0.2 (Android)")
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        try {
            JSONObject(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
    }

    suspend fun search(text: String, near: Point?): List<Place> {
        // Two decimals, about 1 km, is enough to rank nearby results first.
        val bias = near?.let { "&lat=%.2f&lon=%.2f".format(java.util.Locale.US, it.lat, it.lng) }.orEmpty()
        val found = get("https://photon.komoot.io/api/?limit=8$bias&q=" + URLEncoder.encode(text, "UTF-8"))
            .getJSONArray("features")
        return (0 until found.length()).map { i ->
            val item = found.getJSONObject(i)
            val info = item.getJSONObject("properties")
            val at = item.getJSONObject("geometry").getJSONArray("coordinates")
            val detail = listOf("street", "district", "city", "state").map { info.optString(it) }
                .filter { it.isNotEmpty() }.distinct().joinToString(", ")
            Place(info.optString("name").ifEmpty { detail }, detail, Point(at.getDouble(1), at.getDouble(0)))
        }.distinctBy { it.name + it.detail }
    }

    suspend fun route(from: Point, to: Point): Route {
        val answer = get(
            "https://router.project-osrm.org/route/v1/driving/" +
                "${from.lng},${from.lat};${to.lng},${to.lat}?steps=true&overview=false&geometries=geojson"
        )
        val steps = answer.getJSONArray("routes").getJSONObject(0).getJSONArray("legs")
            .getJSONObject(0).getJSONArray("steps")
        return withContext(Dispatchers.Default) {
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
            Route(points, turns, starts, seconds)
        }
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
