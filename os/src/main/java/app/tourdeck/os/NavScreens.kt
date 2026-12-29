package app.tourdeck.os

import androidx.compose.foundation.background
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
        if (status.isNotEmpty()) Text(status, Modifier.padding(16.dp), Color.LightGray, fontSize = 20.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(places) { place ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
                        .clickable {
                            Nav.plan(place)
                            onClose()
                        }.padding(16.dp)
                ) {
                    Text(place.name, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(place.detail, color = Color.LightGray, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Search button, route preview or live guidance, drawn over the map. */
@Composable
fun BoxScope.NavOverlay(onSearch: () -> Unit) {
    val context = LocalContext.current
    when (Nav.phase) {
        Nav.Phase.Idle -> BigButton(
            "Where to?", Modifier.align(Alignment.TopEnd).padding(12.dp).height(60.dp), onSearch
        )

        Nav.Phase.Loading, Nav.Phase.Preview -> Bar {
            Column(Modifier.weight(1f)) {
                Text(
                    Nav.place?.name.orEmpty(), color = Color.White, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                val route = Nav.route
                Text(
                    when {
                        Nav.phase == Nav.Phase.Loading -> "Finding a route"
                        route != null -> "${distanceText(route.metres)}  ·  ${durationText(route.seconds)}\nRoute by OSRM"
                        else -> Nav.message
                    }, color = Color.LightGray, fontSize = 16.sp, maxLines = 2
                )
            }
            BigButton("Cancel", Modifier.height(56.dp)) { Nav.stop() }
            if (Nav.route != null) PrimaryButton("Start") { Nav.start(context) }
            else if (Nav.phase == Nav.Phase.Preview) PrimaryButton("Retry") { Nav.place?.let(Nav::plan) }
        }

        Nav.Phase.Driving -> {
            Nav.next?.let { TurnBanner(it) }
            Bar {
                Column(Modifier.weight(1f)) {
                    val arrival = Date(System.currentTimeMillis() + (Nav.secondsLeft * 1000).toLong())
                    Text(
                        SimpleDateFormat("h:mm a", Locale.getDefault()).format(arrival),
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        Nav.message.ifEmpty { "${distanceText(Nav.metresLeft)}  ·  ${durationText(Nav.secondsLeft)}" },
                        color = Color.LightGray, fontSize = 16.sp, maxLines = 2
                    )
                }
                BigButton("End", Modifier.height(56.dp)) { Nav.stop() }
            }
        }

        Nav.Phase.Arrived -> Bar {
            Text("You have arrived", Modifier.weight(1f), Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            PrimaryButton("Done") { Nav.stop() }
        }
    }
}

@Composable
private fun BoxScope.TurnBanner(turn: Turn) {
    val angle = when (turn.modifier) {
        "slight right" -> 45f
        "right" -> 90f
        "sharp right" -> 135f
        "uturn" -> 180f
        "sharp left" -> -135f
        "left" -> -90f
        "slight left" -> -45f
        else -> 0f
    }
    // Starts to the right of the speed badge.
    Row(
        Modifier.align(Alignment.TopStart).padding(start = 124.dp, top = 12.dp, end = 12.dp)
            .widthIn(max = 520.dp).background(Color(0xFF14532D), RoundedCornerShape(20.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painterResource(if (turn.arrive) R.drawable.os_ic_flag else R.drawable.os_ic_arrow), null,
            Modifier.size(56.dp).rotate(if (turn.arrive) 0f else angle), Color.White
        )
        Column {
            Text(distanceText(Nav.toNext), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(turn.text, color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BoxScope.Bar(content: @Composable RowScope.() -> Unit) {
    // Sits above the map credit, which has to stay visible.
    Row(
        Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 36.dp)
            .widthIn(max = 560.dp).fillMaxWidth()
            .background(Panel, RoundedCornerShape(20.dp)).padding(12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content = content
    )
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(56.dp).clip(RoundedCornerShape(16.dp)).background(Accent)
            .clickable(onClick = onClick).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}
