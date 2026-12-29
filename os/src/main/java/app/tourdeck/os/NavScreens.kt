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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Date

private sealed interface Found {
    data object Nothing : Found
    data object Searching : Found
    data object NoInternet : Found
    class Places(val list: List<Place>) : Found
}

@Composable
fun SearchScreen(modifier: Modifier, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<Found>(Found.Nothing) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun search() {
        if (text.isBlank() || found == Found.Searching) return
        keyboard?.hide()
        found = Found.Searching
        scope.launch {
            found = try {
                Found.Places(MapServices.search(text.trim(), Drive.location?.let { Point(it.latitude, it.longitude) }))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Found.NoInternet
            }
        }
    }

    Column(modifier.padding(DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.M.u)) {
        Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.M.u), verticalAlignment = Alignment.CenterVertically) {
            DeckSearchField(text, { text = it }, "Where to?", Modifier.weight(1f).focusRequester(focus)) { search() }
            val button = Modifier.heightIn(min = DeckSize.TOUCH_PAGE.dp)
            DeckButton("Search", button, DeckKind.Primary, enabled = text.isNotBlank(), loading = found == Found.Searching) { search() }
            DeckButton("Close", button, onTap = onClose)
        }
        when (val now = found) {
            Found.Nothing -> Unit
            Found.Searching -> DeckMessage("Searching", Modifier.fillMaxWidth(), loading = true)
            Found.NoInternet -> DeckMessage(
                "Search needs an internet connection", Modifier.fillMaxWidth(), tone = DeckTone.Warning, action = "Try again"
            ) { search() }
            is Found.Places -> if (now.list.isEmpty()) DeckMessage(
                "Nothing found", Modifier.fillMaxWidth(), "Try another name, or add the town.", R.drawable.os_ic_search
            ) else LazyColumn(verticalArrangement = Arrangement.spacedBy(DeckSpace.S.u)) {
                items(now.list) { place ->
                    DeckListRow(place.name, place.detail, tapLabel = "Show the route") {
                        Nav.plan(place)
                        onClose()
                    }
                }
            }
        }
    }
}

/** What the card over the map says. */
internal class Advice(val icon: Int, val angle: Float, val big: String, val small: String, val warning: Boolean = false)

/** From live guidance only. GPS and route problems come before the turn, which may be out of date then. */
internal fun advice(gps: Drive.Gps): Advice? {
    val place = Nav.place?.name.orEmpty()
    return when (Nav.phase) {
        Nav.Phase.Idle -> null
        Nav.Phase.Loading -> Advice(R.drawable.os_ic_route, 0f, "Finding a route", place)
        Nav.Phase.Preview -> {
            val route = Nav.route
            if (route != null) Advice(
                R.drawable.os_ic_flag, 0f, distanceText(route.metres), "${durationText(route.seconds)}  •  $place"
            ) else Advice(R.drawable.os_ic_route, 0f, "No route", Nav.message, true)
        }
        Nav.Phase.Arrived -> Advice(R.drawable.os_ic_flag, 0f, "You have arrived", place)
        Nav.Phase.Driving -> {
            val turn = Nav.next
            when {
                gps != Drive.Gps.Live -> Advice(R.drawable.os_ic_pin, 0f, "No GPS signal", "Guidance is paused", true)
                Nav.message.isNotEmpty() -> Advice(R.drawable.os_ic_route, 0f, "Off the route", Nav.message, true)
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
    val advice = advice(Drive.gps)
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
            if (Nav.route != null) Choice("Start", DeckKind.Primary) { Nav.start(context) }
            else Choice("Retry", DeckKind.Primary) { Nav.place?.let(Nav::plan) }
        }
        Nav.Phase.Arrived -> Choices(bottom) { Choice("Done", DeckKind.Primary) { Nav.stop() } }
        Nav.Phase.Driving -> MapCard(bottom, "Open navigation", open) {
            Column(Modifier.weight(1f)) {
                // Without a position nobody knows when.
                val known = Drive.gps == Drive.Gps.Live
                val arrival = Date(System.currentTimeMillis() + (Nav.secondsLeft * 1000).toLong())
                Row {
                    DeckText("ETA", DeckType.Body, Modifier.alignByBaseline().padding(end = DeckSpace.S.u))
                    DeckText(
                        if (known) DateFormat.getTimeFormat(context).format(arrival) else "--:--", DeckType.Title,
                        Modifier.alignByBaseline()
                    )
                }
                DeckText(
                    if (known) "${durationText(Nav.secondsLeft)}  •  ${distanceText(Nav.metresLeft)}" else "Waiting for GPS",
                    DeckType.Body, lines = 2
                )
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
