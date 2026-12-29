package app.tourdeck.os

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Routes by a Valhalla server. Its motorcycle profile keeps off roads that OpenStreetMap marks as closed to motorcycles.
 * It knows nothing that is not on that map. The address comes from the build, never from here: the free public server
 * does not allow a navigation app that is sold. See TOUR_DECK_ROUTING_PROVIDER_AUDIT.md.
 */
internal class ValhallaRoutes(server: String) : RouteProvider {
    private val server = server.trimEnd('/')
    override val name = "Valhalla"
    override val profiles = setOf(TravelProfile.Motorcycle)

    override suspend fun routes(request: RouteRequest): List<Route> {
        // A question for a certain hour gets no alternatives. So the hour only matters when a road on the way has hours.
        if (!request.alternatives) return ask(request, now = true)
        val any = ask(request, now = false)
        if (any.none { it.facts.timeLimits == true }) return any
        val open = try {
            ask(request, now = true).first()
        } catch (e: MapException) {
            // Without that answer nobody knows if the roads are open. The routes say so by themselves.
            return any
        }
        return listOf(open) + any.filter { abs(it.metres - open.metres) > SAME_M }.take(2)
    }

    private suspend fun ask(request: RouteRequest, now: Boolean): List<Route> {
        fun place(point: Point) = JSONObject().put("lat", point.lat).put("lon", point.lng)
        val from = place(request.from)
        request.heading?.let { from.put("heading", it.roundToInt().mod(360)).put("heading_tolerance", 60) }
        val question = JSONObject()
            .put("locations", JSONArray().put(from).put(place(request.to)))
            .put("costing", "motorcycle").put("units", "kilometers").put("language", "en-US")
        // "Now" by the clock of the place where the trip starts.
        if (now) question.put("date_time", JSONObject().put("type", 0)) else question.put("alternates", 2)
        val reply = Routing.ask("$server/route?json=" + URLEncoder.encode(question.toString(), "UTF-8"))
        if (reply.code >= 400) throw MapException(
            when (reply.json.optInt("error_code")) {
                170, 442, 154 -> MapProblem.NoRoute
                171 -> MapProblem.NoRoad
                else -> MapProblem.BadAnswer
            }
        )
        return withContext(Dispatchers.Default) {
            try {
                val others = reply.json.optJSONArray("alternates") ?: JSONArray()
                (listOf(reply.json.getJSONObject("trip")) + (0 until others.length()).map { others.getJSONObject(it).getJSONObject("trip") })
                    .map { read(it, request.to) }
            } catch (e: JSONException) {
                throw MapException(MapProblem.BadAnswer, e)
            } catch (e: IndexOutOfBoundsException) {
                throw MapException(MapProblem.BadAnswer, e)
            }
        }
    }

    private fun read(trip: JSONObject, to: Point): Route {
        val leg = trip.getJSONArray("legs").getJSONObject(0)
        val points = decode(leg.getString("shape"))
        if (points.size < 2) throw MapException(MapProblem.BadAnswer)
        val along = DoubleArray(points.size)
        for (i in 1 until points.size) along[i] = along[i - 1] + Route.distance(points[i - 1], points[i])
        val steps = leg.getJSONArray("maneuvers")
        val starts = DoubleArray(steps.length())
        val seconds = DoubleArray(steps.length())
        val turns = mutableListOf<Turn>()
        val roads = mutableMapOf<String, Double>()
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            starts[i] = along[step.getInt("begin_shape_index")]
            seconds[i] = step.getDouble("time")
            turn(step, starts[i])?.let(turns::add)
            step.optJSONArray("street_names")?.optString(0)?.takeIf { it.isNotBlank() }
                ?.let { roads[it] = (roads[it] ?: 0.0) + step.optDouble("length", 0.0) }
        }
        val summary = trip.getJSONObject("summary")
        fun fact(key: String) = if (summary.has(key)) summary.getBoolean(key) else null
        return Route(
            points, turns, starts, seconds, roads.entries.sortedByDescending { it.value }.take(2).joinToString(", ") { it.key },
            Route.distance(points.last(), to), name, TravelProfile.Motorcycle, RouteFacts(fact("has_toll"), fact("has_time_restrictions"))
        )
    }

    /** The words are the ones of the server. Its numbers for the kinds of turns are in its documentation. */
    private fun turn(step: JSONObject, at: Double): Turn? {
        val words = step.optString("instruction").trim().trimEnd('.').ifEmpty { NO_WORDS }
        fun turn(modifier: String, kind: TurnKind = TurnKind.Turn) = Turn(words, modifier, false, at, kind)
        return when (step.getInt("type")) {
            4, 5, 6 -> Turn("Arrive at your destination", "straight", true, at)
            9, 18, 20, 23, 37 -> turn("slight right")
            10 -> turn("right")
            11 -> turn("sharp right")
            12, 13 -> turn("uturn", TurnKind.UTurn)
            14 -> turn("sharp left")
            15 -> turn("left")
            16, 19, 21, 24, 38 -> turn("slight left")
            17, 22, 25, 28 -> turn("straight")
            26 -> turn("straight", TurnKind.Roundabout)
            // Setting off, a new road name, leaving a roundabout or a ferry: nothing to do for the rider.
            else -> null
        }
    }

    companion object {
        /** Two routes that differ by less are the same one, asked for twice. */
        private const val SAME_M = 500.0

        /** The line comes packed: differences in millionths of a degree, five bits to a letter. */
        internal fun decode(text: String): List<Point> {
            val points = mutableListOf<Point>()
            var at = 0
            var lat = 0
            var lng = 0
            fun number(): Int {
                var result = 0
                var shift = 0
                do {
                    val bits = text[at++].code - 63
                    result = result or ((bits and 31) shl shift)
                    shift += 5
                } while (bits >= 32)
                return if (result and 1 != 0) (result shr 1).inv() else result shr 1
            }
            while (at < text.length) {
                lat += number()
                lng += number()
                points += Point(lat / 1e6, lng / 1e6)
            }
            return points
        }
    }
}
