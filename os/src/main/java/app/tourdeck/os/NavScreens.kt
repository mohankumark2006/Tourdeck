package app.tourdeck.os

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Date

@Composable
fun SearchScreen(modifier: Modifier, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var places by remember { mutableStateOf(emptyList<Place>()) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun search() {
        if (text.isBlank()) return
        keyboard?.hide()
        places = emptyList()
        status = "Searching"
        scope.launch {
            try {
                places = MapServices.search(text.trim(), Drive.location?.let { Point(it.latitude, it.longitude) })
                status = if (places.isEmpty()) "Nothing found" else ""
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Search needs an internet connection"
            }
        }
    }

    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                text, { text = it }, Modifier.weight(1f).focusRequester(focus),
                textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
                placeholder = { Text("Where to?", fontSize = 22.sp) },
                singleLine = true, shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() })
            )
            BigButton("Search", Modifier.height(56.dp)) { search() }
            BigButton("Close", Modifier.height(56.dp), onClose)
        }
        if (status.isNotEmpty()) Text(status, Modifier.padding(16.dp), Deck.TextSoft, fontSize = 20.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(places) { place ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Deck.Surface)
                        .clickable {
                            Nav.plan(place)
                            onClose()
                        }.padding(16.dp)
                ) {
                    Text(place.name, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(place.detail, color = Deck.TextSoft, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val top = Modifier.align(Alignment.TopStart).padding(20.u).then(width)
    val bottom = Modifier.align(Alignment.BottomStart).padding(16.u).then(width)
    val advice = advice(Drive.gps)
    if (advice == null) {
        MapCard(top.clickable(onClickLabel = "Search", onClick = onSearch)) {
            Icon(painterResource(R.drawable.os_ic_search), null, Modifier.size(52.u), Deck.Cyan)
            Column {
                DeckText("Where to?", 36, weight = FontWeight.SemiBold)
                DeckText("No active route", 25, color = Deck.TextSoft)
            }
        }
        return
    }
    val color = if (advice.warning) Deck.Warning else Deck.Text
    MapCard(if (full) top else top.clickable(onClickLabel = "Open navigation", onClick = onOpen)) {
        Icon(painterResource(advice.icon), null, Modifier.size(76.u).rotate(advice.angle), color)
        Column {
            DeckText(advice.big, 40, color = color, weight = FontWeight.SemiBold)
            DeckText(advice.small, 27, lines = 2)
        }
    }
    when (Nav.phase) {
        Nav.Phase.Idle -> Unit
        Nav.Phase.Loading -> Choices(bottom) { Choice("Cancel", false) { Nav.stop() } }
        Nav.Phase.Preview -> Choices(bottom) {
            Choice("Cancel", false) { Nav.stop() }
            if (Nav.route != null) Choice("Start", true) { Nav.start(context) }
            else Choice("Retry", true) { Nav.place?.let(Nav::plan) }
        }
        Nav.Phase.Arrived -> Choices(bottom) { Choice("Done", true) { Nav.stop() } }
        Nav.Phase.Driving -> MapCard(if (full) bottom else bottom.clickable(onClickLabel = "Open navigation", onClick = onOpen)) {
            Column(Modifier.weight(1f)) {
                // Without a position nobody knows when.
                val known = Drive.gps == Drive.Gps.Live
                val arrival = Date(System.currentTimeMillis() + (Nav.secondsLeft * 1000).toLong())
                Row {
                    DeckText("ETA", 28, Modifier.alignByBaseline().padding(end = 14.u))
                    DeckText(
                        if (known) DateFormat.getTimeFormat(context).format(arrival) else "--:--", 36, Modifier.alignByBaseline(),
                        weight = FontWeight.SemiBold
                    )
                }
                DeckText(
                    if (known) "${durationText(Nav.secondsLeft)}  •  ${distanceText(Nav.metresLeft)}" else "Waiting for GPS", 28
                )
            }
            Spacer(Modifier.size(1.dp, 76.u).background(Deck.Edge))
            if (full) Choice("End", false) { Nav.stop() }
            else Icon(painterResource(R.drawable.os_ic_pin), null, Modifier.size(50.u), Deck.Text)
        }
    }
}

@Composable
private fun MapCard(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(26.u)
    Row(
        // Solid enough to read over any map.
        modifier.heightIn(min = 118.u).background(Deck.SurfaceLow, shape).deckPanel(26.u)
            .padding(horizontal = 26.u, vertical = 12.u),
        Arrangement.spacedBy(24.u), Alignment.CenterVertically, content
    )
}

@Composable
private fun Choices(modifier: Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier, Arrangement.spacedBy(16.u), content = content)

@Composable
private fun RowScope.Choice(label: String, main: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.u)
    Box(
        Modifier.weight(1f).heightIn(min = maxOf(52.dp, 104.u)).clip(shape).background(if (main) Deck.Cyan else Deck.Raised)
            .border(1.dp, if (main) Deck.Cyan else Deck.Edge, shape).clickable(onClick = onClick),
        Alignment.Center
    ) { DeckText(label, 36, color = if (main) Color.Black else Deck.Text, weight = FontWeight.Bold) }
}
