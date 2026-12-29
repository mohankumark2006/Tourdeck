package app.tourdeck.os

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.floor

// ---- Music ----

@Composable
fun MusicCard(modifier: Modifier) {
    Column(modifier.deckPanel().padding(horizontal = 30.u, vertical = 22.u), Arrangement.SpaceBetween) {
        Row(horizontalArrangement = Arrangement.spacedBy(26.u), verticalAlignment = Alignment.CenterVertically) {
            Artwork(124.u, 26.u)
            SongText(34, 28, Modifier.weight(1f))
            LikeButton(DeckLayout.TOUCH.dp)
        }
        SongProgress(23)
        PlayerButtons(84.u.coerceAtLeast(DeckLayout.TOUCH.dp), Modifier.fillMaxWidth())
    }
}

@Composable
fun Artwork(size: Dp, corner: Dp) {
    val art = MediaHub.art
    val picture = remember(art) { art?.asImageBitmap() }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(Deck.Raised), Alignment.Center
    ) {
        if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(R.drawable.os_ic_music), null, Modifier.size(size / 2), Deck.Cyan)
    }
}

@Composable
fun SongText(title: Int, artist: Int, modifier: Modifier) {
    val context = LocalContext.current
    val access = MediaHub.hasAccess
    val named = MediaHub.title.isNotEmpty()
    Column(
        if (access) modifier else modifier.heightIn(min = DeckLayout.TOUCH.dp).clickable {
            context.startActivity(MediaHub.accessSettings(context))
        }, Arrangement.Center
    ) {
        DeckText(
            when {
                !access -> "Song info is off"
                named -> MediaHub.title
                MediaHub.connected -> "Unknown song"
                else -> "Nothing playing"
            }, title, weight = FontWeight.SemiBold, lines = if (named) 2 else 1
        )
        DeckText(
            when {
                !access -> "Tap to allow"
                MediaHub.connected -> MediaHub.artist.ifEmpty { "Unknown artist" }
                else -> "Play starts your last player"
            }, artist, color = if (access) Deck.TextSoft else Deck.Cyan, lines = if (named) 1 else 2
        )
    }
}

/** Only for music apps that let others like a song. */
@Composable
fun LikeButton(size: Dp) {
    val liked = MediaHub.liked ?: return
    Box(Modifier.size(size).clip(CircleShape).clickable { MediaHub.like() }, Alignment.Center) {
        Icon(
            painterResource(if (liked) R.drawable.os_ic_heart_full else R.drawable.os_ic_heart),
            if (liked) "Remove from favourites" else "Add to favourites", Modifier.size(50.u),
            if (liked) Deck.Cyan else Color.White
        )
    }
}

private fun clock(ms: Long) = String.format(Locale.US, "%d:%02d", ms / 60_000, ms / 1000 % 60)

/** The line and its two times. Moves by its own clock between the player's reports, and only while music plays. */
@Composable
fun SongProgress(text: Int) {
    val length = MediaHub.durationMs
    val known = length > 0
    val seekable = known && MediaHub.canSeek
    var position by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf<Float?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(length, MediaHub.playing, MediaHub.title, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            position = MediaHub.positionMs()
            while (MediaHub.playing) {
                delay(1000)
                position = MediaHub.positionMs()
            }
        }
    }
    fun finish() {
        held?.let {
            position = (it * length).toLong()
            MediaHub.seekTo(position)
        }
        held = null
    }
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(34.u).then(if (!seekable) Modifier else Modifier.pointerInput(length) {
                detectTapGestures {
                    held = (it.x / size.width).coerceIn(0f, 1f)
                    finish()
                }
            }.pointerInput(length) {
                detectHorizontalDragGestures(onDragEnd = ::finish, onDragCancel = { held = null }) { change, _ ->
                    held = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            })
        ) {
            val share = held ?: if (known) (position.toFloat() / length).coerceIn(0f, 1f) else 0f
            val y = size.height / 2
            val line = 4.dp.toPx()
            drawLine(Color(0xFF33464F), Offset(0f, y), Offset(size.width, y), line, StrokeCap.Round)
            if (known) {
                val end = Offset(size.width * share, y)
                drawLine(Deck.Cyan, Offset(0f, y), end, line * 2.6f, StrokeCap.Round, alpha = 0.15f)
                drawLine(Deck.Cyan, Offset(0f, y), end, line, StrokeCap.Round)
                if (seekable) drawCircle(Color.White, line * 1.25f, end)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            DeckText(if (known) clock(held?.let { (it * length).toLong() } ?: position) else "-:--", text)
            DeckText(if (known) clock(length) else "-:--", text)
        }
    }
}

@Composable
fun PlayerButtons(size: Dp, modifier: Modifier) {
    val context = LocalContext.current
    val playing = MediaHub.playing
    Row(modifier, Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        PlayerButton(R.drawable.os_ic_previous, "Previous", size, false) {
            MediaHub.key(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
        PlayerButton(
            if (playing) R.drawable.os_ic_pause else R.drawable.os_ic_play, if (playing) "Pause" else "Play", size, true
        ) { MediaHub.key(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        PlayerButton(R.drawable.os_ic_next, "Next", size, false) {
            MediaHub.key(context, KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }
}

@Composable
private fun PlayerButton(icon: Int, label: String, size: Dp, main: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(if (main) Modifier.background(Deck.Cyan.copy(alpha = 0.1f)).border(2.dp, Deck.Cyan, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        Alignment.Center
    ) { Icon(painterResource(icon), label, Modifier.size(size * 0.62f), Color.White) }
}

// ---- Weather ----

@Composable
fun WeatherCard(weather: Weather, modifier: Modifier) {
    val now = weather as? Weather.Now
    Row(
        modifier.deckPanel().padding(horizontal = 26.u), Arrangement.spacedBy(18.u), Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(108.u)) { drawSky(now?.sky) }
        Column(Modifier.weight(1f)) {
            if (now != null) {
                DeckText("${now.celsius}°C", 52, weight = FontWeight.SemiBold)
                DeckText(now.description, 26, lines = 2)
            } else {
                DeckText("--°C", 46, color = Deck.Off, weight = FontWeight.SemiBold)
                DeckText(
                    if (weather is Weather.Unavailable) weather.reason else "Loading weather", 25, color = Deck.TextSoft, lines = 2
                )
            }
        }
        if (now != null) {
            Spacer(Modifier.size(1.dp, 82.u).background(Deck.Edge))
            Icon(painterResource(R.drawable.os_ic_pin), null, Modifier.size(34.u), Deck.Cyan)
            DeckText(now.place, 26, Modifier.widthIn(max = 140.u))
        }
    }
}

/** Null draws an empty cloud: nothing is known. */
private fun DrawScope.drawSky(sky: Weather.Sky?) {
    val s = size.minDimension
    fun sun(c: Offset, r: Float) {
        repeat(8) {
            rotate(it * 45f, c) {
                drawLine(Color(0xFFFFC400), Offset(c.x + r * 1.35f, c.y), Offset(c.x + r * 1.75f, c.y), s * 0.045f, StrokeCap.Round)
            }
        }
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFD640), Color(0xFFFF9D00)), c.y - r, c.y + r), r, c)
    }
    fun cloud(top: Float, light: Color, dark: Color) {
        val fill = Brush.verticalGradient(listOf(light, dark), top, top + s * 0.42f)
        drawCircle(fill, s * 0.16f, Offset(s * 0.34f, top + s * 0.25f))
        drawCircle(fill, s * 0.21f, Offset(s * 0.57f, top + s * 0.18f))
        drawCircle(fill, s * 0.14f, Offset(s * 0.79f, top + s * 0.28f))
        drawRoundRect(fill, Offset(s * 0.18f, top + s * 0.2f), Size(s * 0.75f, s * 0.22f), CornerRadius(s * 0.11f))
    }
    fun drops(color: Color, length: Float) = listOf(0.35f, 0.55f, 0.75f).forEach {
        drawLine(color, Offset(s * it, s * 0.72f), Offset(s * (it - length / 3), s * (0.72f + length)), s * 0.05f, StrokeCap.Round)
    }
    val white = Color.White
    val grey = Color(0xFFB9C6CE)
    when (sky) {
        Weather.Sky.Clear -> sun(Offset(s / 2, s / 2), s * 0.25f)
        Weather.Sky.PartlyCloudy -> {
            sun(Offset(s * 0.42f, s * 0.38f), s * 0.2f)
            cloud(s * 0.46f, white, grey)
        }
        Weather.Sky.Cloudy -> cloud(s * 0.28f, white, grey)
        Weather.Sky.Rain -> { cloud(s * 0.2f, white, grey); drops(Deck.Cyan, 0.16f) }
        Weather.Sky.Snow -> { cloud(s * 0.2f, white, grey); drops(white, 0.01f) }
        Weather.Sky.Storm -> { cloud(s * 0.2f, grey, Color(0xFF5C6B74)); drops(Color(0xFFFFC400), 0.2f) }
        Weather.Sky.Fog -> {
            cloud(s * 0.16f, white, grey)
            for (y in listOf(0.72f, 0.86f)) drawLine(grey, Offset(s * 0.2f, s * y), Offset(s * 0.9f, s * y), s * 0.05f, StrokeCap.Round)
        }
        null -> cloud(s * 0.28f, Color(0xFF33464F), Color(0xFF1B2A32))
    }
}

// ---- Distances ----

/** Rounded down: a distance that was not ridden yet is not shown. */
internal fun kilometres(metres: Double): String {
    val km = metres / 1000
    return if (km < 1000) String.format(Locale.US, "%.1f km", floor(km * 10) / 10)
    else String.format(Locale.US, "%,d km", km.toLong())
}

@Composable
fun RideBar(modifier: Modifier, onTrip: () -> Unit) {
    // The text changes every 100 metres, the numbers behind it every second.
    val total by remember { derivedStateOf { kilometres(Drive.totalMetres) } }
    val trip by remember { derivedStateOf { kilometres(Drive.metres.toDouble()) } }
    Row(modifier.deckPanel(56.u), verticalAlignment = Alignment.CenterVertically) {
        RideNumber(R.drawable.os_ic_road, "Software\nOdometer", total, Modifier.weight(1.12f))
        Spacer(Modifier.size(2.dp, 50.u).background(Deck.Cyan))
        RideNumber(
            R.drawable.os_ic_route, "Trip", trip,
            Modifier.weight(1f).clip(RoundedCornerShape(56.u)).clickable(onClickLabel = "Open trips", onClick = onTrip)
        )
    }
}

@Composable
private fun RideNumber(icon: Int, label: String, value: String, modifier: Modifier) {
    Row(modifier.fillMaxHeight().padding(horizontal = 40.u), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(62.u), Color.White)
        DeckText(label, 25, Modifier.padding(start = 20.u), Deck.TextSoft, lines = 2)
        DeckText(
            value, 40, Modifier.weight(1f).padding(start = 12.u), weight = FontWeight.SemiBold,
            align = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}
