package app.tourdeck.os

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.delay

/** What the route is made for. A provider only offers what its engine really knows. */
enum class TravelProfile(val label: String) { Motorcycle("Motorcycle"), Car("Car") }

/** [heading] is where the rider is moving to, for a new route on the way. Without it the route may begin with a U-turn. */
class RouteRequest(
    val from: Point, val to: Point, val profile: TravelProfile, val alternatives: Boolean = true, val heading: Float? = null
)

/** What a provider says about a whole route. Null means that it says nothing, which is not the same as no. */
class RouteFacts(val tolls: Boolean? = null, val timeLimits: Boolean? = null)

/** One engine on one server. Screens and guidance never see more of it than this. */
interface RouteProvider {
    val name: String
    val profiles: Set<TravelProfile>

    /** The best route first, never an empty list. Every failure is a [MapException]. */
    suspend fun routes(request: RouteRequest): List<Route>
}

/** Chooses the provider for a profile, and checks what all providers have in common. */
object Routing {
    /** Farther than this from any road, the route would lead to some other place. */
    const val TOO_FAR_FROM_ROAD = 5_000.0

    /** The first one that knows a profile gets the question. Motorcycles need a server of one's own, see the documents. */
    internal var providers: List<RouteProvider> = standard()
    internal var budget = RequestBudget()

    internal fun standard() = listOfNotNull(
        BuildConfig.MOTORCYCLE_SERVER.takeIf { it.startsWith("https://") }?.let(::ValhallaRoutes), OsrmRoutes
    )

    val profiles get() = TravelProfile.entries.filter { profile -> providers.any { profile in it.profiles } }

    suspend fun routes(request: RouteRequest): List<Route> {
        if (!request.from.isReal || !request.to.isReal) throw MapException(MapProblem.NoRoad)
        val provider = providers.firstOrNull { request.profile in it.profiles } ?: throw MapException(MapProblem.NoRoute)
        val asked = SystemClock.elapsedRealtime()
        val routes = provider.routes(request)
        // No place in here: this is for measuring only.
        Log.d("TourdeckRoute", "${provider.name} ${request.profile}: ${routes.size} in ${SystemClock.elapsedRealtime() - asked} ms")
        val best = routes.first()
        // The services take the nearest road, even one in another country.
        if (best.short > TOO_FAR_FROM_ROAD || Route.distance(request.from, best.points.first()) > TOO_FAR_FROM_ROAD)
            throw MapException(MapProblem.NoRoad)
        return routes
    }

    /** Every question to a route server goes through here, so that none of them gets more than it allows. */
    internal suspend fun ask(url: String): MapServices.Reply {
        budget.take()
        return MapServices.ask(url)
    }
}

/** The servers allow one request a second, and ten a minute for the whole app. One phone stays below that. */
internal class RequestBudget(
    private val gapMs: Long = 1_000, private val perMinute: Int = 6, private val now: () -> Long = SystemClock::elapsedRealtime
) {
    private val taken = ArrayDeque<Long>()

    suspend fun take() {
        while (taken.isNotEmpty() && now() - taken.first() >= 60_000) taken.removeFirst()
        if (taken.size >= perMinute) throw MapException(MapProblem.Busy)
        val wait = (taken.lastOrNull() ?: -gapMs) + gapMs - now()
        taken += now() + wait.coerceAtLeast(0)
        if (wait > 0) delay(wait)
    }
}
