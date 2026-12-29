package app.tourdeck.os

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Routes by the public demo server of OSRM. It knows cars only, and says nothing about tolls or roads closed to
 * motorcycles. Fine for light use, see TOUR_DECK_ROUTING_PROVIDER_AUDIT.md.
 */
internal object OsrmRoutes : RouteProvider {
    override val name = "OSRM"
    override val profiles = setOf(TravelProfile.Car)

    override suspend fun routes(request: RouteRequest): List<Route> {
        // The road under the rider can point another way than the rider. Better a U-turn than no route.
        if (request.heading != null) try {
            return ask(request, "&bearings=${request.heading.roundToInt().mod(360)},60;")
        } catch (e: MapException) {
            if (e.problem != MapProblem.NoRoute) throw e
        }
        return ask(request, "")
    }

    private suspend fun ask(request: RouteRequest, heading: String): List<Route> {
        val from = request.from
        val to = request.to
        val reply = Routing.ask(
            "https://router.project-osrm.org/route/v1/driving/" +
                "${from.lng},${from.lat};${to.lng},${to.lat}?steps=true&overview=false&geometries=geojson" + heading +
                if (request.alternatives) "&alternatives=2" else ""
        )
        val code = reply.json.optString("code")
        if (reply.code >= 400) throw MapException(
            if (code in listOf("NoRoute", "NoSegment")) MapProblem.NoRoute else MapProblem.BadAnswer
        )
        if (code != "Ok") throw MapException(MapProblem.NoRoute)
        return withContext(Dispatchers.Default) {
            try {
                val list = reply.json.getJSONArray("routes")
                (0 until list.length()).map { read(list.getJSONObject(it), to) }.ifEmpty { throw MapException(MapProblem.NoRoute) }
            } catch (e: JSONException) {
                throw MapException(MapProblem.BadAnswer, e)
            }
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
        return Route(points, turns, starts, seconds, via, Route.distance(points.last(), to), name)
    }

    private fun turn(step: JSONObject, at: Double): Turn? {
        val move = step.getJSONObject("maneuver")
        val type = move.getString("type")
        val modifier = move.optString("modifier")
        val road = step.optString("name").ifEmpty { step.optString("ref") }
        // What the signs say, as "NH275: Mysuru, Mandya".
        val signs = step.optString("destinations").substringAfter(": ").substringBefore(",").trim()
        val onto = if (road.isNotEmpty()) " onto $road" else if (signs.isNotEmpty()) " toward $signs" else ""
        val side = if ("left" in modifier) "left" else "right"
        val turning = when (modifier) {
            // The service did not say which way. The line on the map does.
            "" -> NO_WORDS
            "straight" -> "Continue$onto"
            "uturn" -> "Make a U-turn"
            "slight left", "slight right" -> "Bear $side$onto"
            "sharp left", "sharp right" -> "Turn sharp $side$onto"
            else -> "Turn $modifier$onto"
        }
        var kind = if (modifier == "uturn") TurnKind.UTurn else TurnKind.Turn
        val text = when (type) {
            // These need no action from the driver.
            "depart", "new name", "notification", "exit roundabout", "exit rotary" -> return null
            "arrive" -> "Arrive at your destination"
            "roundabout", "rotary" -> {
                kind = TurnKind.Roundabout
                if (move.has("exit")) "At the roundabout, take exit ${move.getInt("exit")}$onto" else "Enter the roundabout"
            }
            "roundabout turn" -> if (modifier.isEmpty()) NO_WORDS else "At the roundabout, ${turning.replaceFirstChar(Char::lowercase)}"
            "end of road" -> if (modifier.isEmpty()) NO_WORDS else "At the end of the road, ${turning.replaceFirstChar(Char::lowercase)}"
            "fork" -> if (modifier.isEmpty()) NO_WORDS else if (modifier == "straight") "Keep straight$onto" else "Keep $side$onto"
            "on ramp" -> "Take the ramp$onto"
            "off ramp" -> step.optString("exits").let { if (it.isEmpty()) "Take the exit$onto" else "Take exit $it$onto" }
            "merge" -> "Merge$onto"
            else -> turning
        }
        return Turn(text, modifier.ifEmpty { "straight" }, type == "arrive", at, kind)
    }
}
