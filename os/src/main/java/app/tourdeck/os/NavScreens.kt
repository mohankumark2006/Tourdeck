package app.tourdeck.os

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.*
import java.util.Date

/** Above this many km/h the keyboard does not open by itself. */
private const val RIDING_KMH = 5

@Composable
fun SearchScreen(modifier: Modifier, onClose: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    // Android keeps the words when it ends the process. The answers are asked for again.
    var kept by rememberSaveable { mutableStateOf(PlaceSearch.text) }
    val riding = Drive.gps == Drive.Gps.Live && Drive.speedKmh > RIDING_KMH
    LaunchedEffect(Unit) {
        if (PlaceSearch.text.isEmpty() && kept.isNotEmpty()) PlaceSearch.type(kept)
        if (!riding && PlaceSearch.found !is PlaceSearch.Found.Places) focus.requestFocus()
    }
    LaunchedEffect(PlaceSearch.text) { kept = PlaceSearch.text }
    val found = PlaceSearch.found
    // The internet is back: no need to ask the rider for another tap.
    val online = SystemStatus.online
    LaunchedEffect(online) {
        if (online && (PlaceSearch.found as? PlaceSearch.Found.Problem)?.problem == MapProblem.NoInternet) PlaceSearch.search()
    }
    fun search() {
        keyboard?.hide()
        PlaceSearch.search()
    }

    Column(modifier.imePadding().padding(DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.M.u)) {
        Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.M.u), verticalAlignment = Alignment.CenterVertically) {
            DeckSearchField(PlaceSearch.text, PlaceSearch::type, "Where to?", Modifier.weight(1f).focusRequester(focus)) { search() }
            val button = Modifier.heightIn(min = DeckSize.TOUCH_PAGE.dp)
            DeckButton(
                "Search", button, DeckKind.Primary, enabled = PlaceSearch.text.isNotBlank(), loading = PlaceSearch.searching
            ) { search() }
            DeckButton("Close", button, onTap = onClose)
        }
        if (riding) DeckBadge("You are moving. Stop safely before you type.", DeckTone.Warning)
        when (found) {
            PlaceSearch.Found.Nothing -> if (PlaceSearch.searching) DeckMessage("Searching", Modifier.fillMaxWidth(), loading = true)
            is PlaceSearch.Found.Problem -> DeckMessage(
                if (found.problem == MapProblem.NoInternet) "Search needs an internet connection" else "Search does not answer now",
                Modifier.fillMaxWidth(), tone = DeckTone.Warning, action = "Try again"
            ) { search() }
            is PlaceSearch.Found.Places -> if (found.list.isEmpty()) DeckMessage(
                "Nothing found", Modifier.fillMaxWidth(), "Try another name, or add the town.", R.drawable.os_ic_search
            ) else {
                // Measured once per answer; the rows must not change under a finger.
                val here = remember(found) { Drive.location?.let { Point(it.latitude, it.longitude) } }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(DeckSpace.S.u)) {
                    items(found.list) { place ->
                        DeckListRow(place.name, placeDetail(place, here), tapLabel = "Show the route") {
                            keyboard?.hide()
                            Nav.plan(place)
                            onClose()
                        }
                    }
                    item { DeckText("Search by Photon, © OpenStreetMap", DeckType.Label) }
                }
            }
        }
    }
}

/** The distance is a straight line. The road is longer, and only the route knows how much. */
internal fun placeDetail(place: Place, here: Point?) = listOf(
    place.kind, here?.let { distanceText(Route.distance(it, place.point)) + " direct" }.orEmpty(), place.detail
).filter { it.isNotEmpty() }.joinToString("  •  ")

/** What the card over the map says. */
internal class Advice(val icon: Int, val angle: Float, val big: String, val small: String, val warning: Boolean = false)

/** From live guidance only. GPS and route problems come before the turn, which may be out of date then. */
internal fun advice(gps: Drive.Gps, arrival: (Double) -> String = { "" }): Advice? {
    val place = Nav.place?.name.orEmpty()
    return when (Nav.phase) {
        Nav.Phase.Idle -> null
        Nav.Phase.Loading ->
            if (Nav.waiting) Advice(R.drawable.os_ic_pin, 0f, "Waiting for GPS", "Then the route to $place", true)
            else Advice(R.drawable.os_ic_route, 0f, "Finding a route", place)
        Nav.Phase.Preview -> {
            val route = Nav.route
            if (route != null) Advice(
                R.drawable.os_ic_flag, 0f, distanceText(route.metres),
                listOf(durationText(route.seconds), arrival(route.seconds)).filter { it.isNotEmpty() }.joinToString("  •  ") +
                    "\n$place" + if (route.endsShort) ", ${distanceText(route.short)} from the road" else ""
            ) else {
                val problem = Nav.problem ?: MapProblem.BadAnswer
                Advice(R.drawable.os_ic_route, 0f, problem.title, problem.detail, true)
            }
        }
        Nav.Phase.Arrived -> {
            val route = Nav.route
            if (route?.endsShort == true)
                Advice(R.drawable.os_ic_flag, 0f, "End of the route", "$place is ${distanceText(route.short)} from the road")
            else Advice(R.drawable.os_ic_flag, 0f, "You have arrived", place)
        }
        Nav.Phase.Driving -> {
            val turn = Nav.next
            val toRoute = Nav.toRoute
            when {
                gps != Drive.Gps.Live -> Advice(R.drawable.os_ic_pin, 0f, "No GPS signal", "Guidance is paused", true)
                Nav.message.isNotEmpty() -> Advice(R.drawable.os_ic_route, 0f, "Off the route", Nav.message, true)
                toRoute != null -> Advice(R.drawable.os_ic_route, 0f, distanceText(toRoute), "To the start of the route")
                turn == null -> Advice(R.drawable.os_ic_arrow, 0f, "Follow the route", place)
                else -> Advice(
                    when {
                        turn.arrive -> R.drawable.os_ic_flag
                        turn.modifier == "right" || turn.modifier == "sharp right" -> R.drawable.os_ic_turn_right
                        turn.modifier == "left" || turn.modifier == "sharp left" -> R.drawable.os_ic_turn_left
                        else -> R.drawable.os_ic_arrow
                    },
                    if (turn.arrive) 0f else angle(turn.modifier), distanceText(Nav.toNext), turn.text
                )
            }
        }
    }
}

/** Only for the straight arrow; left and right have pictures of their own. */
private fun angle(modifier: String) = when (modifier) {
    "slight right" -> 45f
    "uturn" -> 180f
    "slight left" -> -45f
    else -> 0f
}

/** The two cards over the map: the next turn above, the arrival or the buttons below. */
@Composable
fun BoxScope.NavOverlay(full: Boolean, onSearch: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    val width = if (full) Modifier.widthIn(max = 760.u).fillMaxWidth() else Modifier.fillMaxWidth()
    val top = Modifier.align(Alignment.TopStart).padding(DeckSpace.L.u).then(width)
    val bottom = Modifier.align(Alignment.BottomStart).padding(DeckSpace.M.u).then(width)
    val open = if (full) null else onOpen
    val clock = remember(context) { DateFormat.getTimeFormat(context) }
    fun arrival(seconds: Double) = clock.format(Date(System.currentTimeMillis() + (seconds * 1000).toLong()))
    val advice = advice(Drive.gps) { "Arrive ${arrival(it)}" }
    if (advice == null) {
        MapCard(top, "Search", onSearch) {
            Icon(painterResource(R.drawable.os_ic_search), null, Modifier.size(DeckSize.ICON.u), Deck.Cyan)
            Column {
                DeckText("Where to?", DeckType.Title)
                DeckText("No active route", DeckType.Label, lines = 2)
            }
        }
        return
    }
    val color = if (advice.warning) Deck.Warning else Deck.Text
    MapCard(top, "Open navigation", open) {
        Icon(painterResource(advice.icon), null, Modifier.size(DeckSize.ICON_LARGE.u).rotate(advice.angle), color)
        Column {
            DeckText(advice.big, DeckType.Number, color = color, lines = 2)
            // The card grows with a long street name.
            DeckText(advice.small, DeckType.Body, lines = 3)
        }
    }
    when (Nav.phase) {
        Nav.Phase.Idle -> Unit
        Nav.Phase.Loading -> Choices(bottom) { Choice("Cancel") { Nav.stop() } }
        Nav.Phase.Preview -> Choices(bottom) {
            Choice("Cancel") { Nav.stop() }
            val routes = Nav.routes
            val at = routes.indexOf(Nav.route)
            if (full && routes.size > 1) Choice("Route ${at + 1} of ${routes.size}") { Nav.choose(routes[(at + 1) % routes.size]) }
            if (Nav.route != null) Choice("Start", DeckKind.Primary) {
                Nav.start(context)
                PlaceSearch.forget()
            }
            else Choice("Retry", DeckKind.Primary) { Nav.place?.let(Nav::plan) }
        }
        Nav.Phase.Arrived -> Choices(bottom) { Choice("Done", DeckKind.Primary) { Nav.stop() } }
        Nav.Phase.Driving -> MapCard(bottom, "Open navigation", open) {
            Column(Modifier.weight(1f)) {
                // Without a position or a route from here nobody knows when.
                val live = Drive.gps == Drive.Gps.Live
                val known = live && Nav.message.isEmpty()
                Row {
                    DeckText("ETA", DeckType.Body, Modifier.alignByBaseline().padding(end = DeckSpace.S.u))
                    DeckText(
                        if (known) arrival(Nav.secondsLeft) else "--:--", DeckType.Title,
                        Modifier.alignByBaseline()
                    )
                }
                DeckText(
                    if (known) "${durationText(Nav.secondsLeft)}  •  ${distanceText(Nav.metresLeft)}" else if (live) "Not known off the route" else "Waiting for GPS",
                    DeckType.Body, lines = 2
                )
                if (full) DeckText("To ${Nav.place?.name.orEmpty()}", DeckType.Label)
            }
            Spacer(Modifier.size(DeckSize.Line, DeckSize.ICON_LARGE.u).background(Deck.Edge))
            if (full) DeckButton("End", Modifier.widthIn(min = 160.u)) { Nav.stop() }
            else Icon(painterResource(R.drawable.os_ic_pin), null, Modifier.size(DeckSize.ICON.u), Deck.Text)
        }
    }
}

@Composable
private fun MapCard(modifier: Modifier, tapLabel: String, onTap: (() -> Unit)?, content: @Composable RowScope.() -> Unit) =
    // Solid enough to read over any map.
    DeckCard(modifier.background(Deck.SurfaceLow, deckShape(DeckRadius.CONTROL)), DeckRadius.CONTROL, tapLabel, onTap) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 118.u).padding(horizontal = DeckSpace.CARD.u, vertical = DeckSpace.S.u),
            Arrangement.spacedBy(DeckSpace.CARD.u), Alignment.CenterVertically, content
        )
    }

@Composable
private fun Choices(modifier: Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier, Arrangement.spacedBy(DeckSpace.M.u), content = content)

@Composable
private fun RowScope.Choice(label: String, kind: DeckKind = DeckKind.Secondary, onTap: () -> Unit) =
    DeckButton(label, Modifier.weight(1f).heightIn(min = maxOf(DeckSize.TOUCH_PAGE.dp, 104.u)), kind, onTap = onTap)
