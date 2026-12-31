package app.tourdeck.os

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.tourdeck.os.design.*
import kotlinx.coroutines.delay
import java.util.Date
import java.util.Locale
import kotlin.math.floor

// ---- Music ----

/** Below this many dp the name of the song needs the room of the picture, which the music page still shows. */
internal const val ROOM_FOR_ART = 230f

@Composable
fun MusicCard(modifier: Modifier, art: Boolean = true) {
    Column(
        modifier.deckPanel().padding(if (art) DeckSpace.CARD.u else DeckSpace.S.u, DeckSpace.L.u), Arrangement.SpaceBetween
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.CARD.u), verticalAlignment = Alignment.CenterVertically) {
            if (art) DeckArtwork(MediaHub.art, 124.u)
            SongText(DeckType.Title, Modifier.weight(1f))
            LikeButton(DeckSize.TOUCH.dp)
        }
        SongProgress()
        PlayerButtons(84.u.coerceAtLeast(DeckSize.TOUCH.dp), Modifier.fillMaxWidth())
    }
}

@Composable
fun SongText(title: DeckStyle, modifier: Modifier, explain: Boolean = false) {
    val context = LocalContext.current
    val access = MediaHub.hasAccess
    val named = MediaHub.title.isNotEmpty()
    Column(
        if (access) modifier else modifier.heightIn(min = DeckSize.TOUCH.dp).deckTap(deckShape(DeckRadius.CONTROL)) {
            MediaHub.openAccessSettings(context)
        }, Arrangement.Center
    ) {
        DeckText(
            when {
                !access -> "Song info is off"
                named -> MediaHub.title
                MediaHub.connected -> "Unknown song"
                else -> "Nothing playing"
            }, title, lines = 2
        )
        DeckText(
            when {
                !access && explain -> "Tap to allow notification access. Android asks for it before it shares the song. " +
                    "TOUR DECK reads no notifications."
                !access -> "Tap to allow"
                MediaHub.connected -> MediaHub.artist.ifEmpty { "Unknown artist" }
                else -> "Play starts your last player"
            }, DeckType.Body, color = if (access) Deck.TextSoft else Deck.Cyan, lines = if (named) 1 else if (explain) 4 else 2
        )
    }
}

/** Shows what the music app says, never what was tapped. Grey and without effect when that app lets nobody like a song. */
@Composable
fun LikeButton(size: Dp) {
    val liked = MediaHub.liked
    if (liked == null) {
        if (MediaHub.connected) DeckIconButton(
            R.drawable.os_ic_heart, "This music app offers no favourites", size = size, iconSize = DeckSize.ICON.u, enabled = false
        ) {}
        return
    }
    DeckIconButton(
        if (liked) R.drawable.os_ic_heart_full else R.drawable.os_ic_heart,
        if (liked) "Remove from favourites" else "Add to favourites", size = size, iconSize = DeckSize.ICON.u,
        color = if (liked) Deck.Cyan else Deck.Text
    ) { MediaHub.like() }
}

private fun clock(ms: Long) = String.format(Locale.US, "%d:%02d", ms / 60_000, ms / 1000 % 60)

/** The line and its two times. Moves by its own clock between the player's reports, and only while music plays. */
@Composable
fun SongProgress(style: DeckStyle = DeckType.Small) {
    val length = MediaHub.durationMs
    val known = length > 0
    var position by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf<Float?>(null) }
    // A finger that is still down when the next song starts does not move that one.
    var heldSong by remember { mutableStateOf("") }
    val song = "${MediaHub.source}/${MediaHub.title}/$length"
    LaunchedEffect(held) {
        // A drag that Android takes away has no end of its own.
        if (held != null) {
            delay(5000)
            held = null
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(length, MediaHub.playing, MediaHub.reports, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            position = MediaHub.positionMs()
            while (MediaHub.playing) {
                delay(1000)
                position = MediaHub.positionMs()
            }
        }
    }
    val shown = held?.takeIf { heldSong == song }?.let { (it * length).toLong() } ?: position
    Column {
        DeckSlider(
            if (known) shown.toFloat() / length else null, "Position in the song", enabled = known && MediaHub.canSeek,
            said = if (known) "${clock(shown)} of ${clock(length)}" else "Unknown", onMove = {
                if (held == null) heldSong = song
                held = it
            }
        ) {
            val old = held != null && heldSong != song
            held = null
            if (old) return@DeckSlider
            position = (it * length).toLong()
            MediaHub.seekTo(position)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            DeckText(if (known) clock(shown) else "-:--", style)
            DeckText(if (known) clock(length) else "-:--", style)
        }
    }
}

@Composable
fun PlayerButtons(size: Dp, modifier: Modifier) {
    val context = LocalContext.current
    DeckPlayerButtons(
        MediaHub.playing, size, modifier, previous = MediaHub.canPrevious, next = MediaHub.canNext,
        onPrevious = { MediaHub.previous(context) }, onPlayPause = { MediaHub.playPause(context) },
        onNext = { MediaHub.next(context) }
    )
}

// ---- Weather ----

/** At a glance: how warm, what sky, where, rain and wind. The last line warns, or says how new all this is. */
@Composable
fun WeatherCard(weather: Weather, modifier: Modifier, onOpen: () -> Unit) {
    val report = weather as? Weather.Report
    Row(
        modifier.deckPanel().deckTap(deckShape(DeckRadius.PANEL), label = "Open the weather", onTap = onOpen)
            .padding(horizontal = DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.M.u), Alignment.CenterVertically
    ) {
        SkyIcon(report?.now?.sky, 84.u)
        Column(Modifier.weight(1f)) {
            if (report != null) {
                DeckText(temperature(report.now.celsius), DeckType.Display)
                if (report.now.words.isNotEmpty()) DeckText(report.now.words, DeckType.Label, color = Deck.Text, lines = 2)
                WeatherNote(report, short = true)
            } else {
                DeckText("--${TemperatureUnit.current.label}", DeckType.Heading, color = Deck.Off)
                DeckText(if (weather is Weather.Unavailable) weather.problem.title else "Loading weather", DeckType.Label, lines = 2)
            }
        }
        // On the narrowest card this leaves room for a temperature of two digits below zero.
        if (report != null) Column(Modifier.widthIn(max = 176.u), Arrangement.spacedBy(DeckSpace.XS.u)) {
            WeatherFact(R.drawable.os_ic_pin, "Weather for", report.place ?: "Near you", 2)
            WeatherFact(R.drawable.os_ic_drop, "Rain forecast for this hour", rainText(report.now) ?: "Not known")
            WeatherFact(R.drawable.os_ic_wind, "Wind", windText(report.now) ?: "Not known")
        }
    }
}

@Composable
private fun WeatherFact(icon: Int, label: String, value: String, lines: Int = 1) =
    Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.XS.u), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), label, Modifier.size(28.u), Deck.Cyan)
        DeckText(value, DeckType.Label, color = Deck.Text, lines = lines)
    }

/** Rain on the way, or that the forecast is a kept one, or since when it is so. */
@Composable
fun WeatherNote(report: Weather.Report, modifier: Modifier = Modifier, short: Boolean = false) {
    val context = LocalContext.current
    val rain = Rain.ahead(report)
    val style = if (short) DeckType.Small else DeckType.Label
    val since = clockTime(context, report.updatedAt)
    when {
        !report.live && short -> DeckText("Cached $since", style, modifier, Deck.Warning)
        rain != null -> DeckText(
            rain.what + if (rain.now) (if (short) " forecast" else " in the forecast for this hour")
                else (if (short) " " else " in the forecast from ") + clockTime(context, rain.at), style, modifier, Deck.Warning, 2
        )
        short -> DeckText("Live $since", style, modifier, Deck.TextSoft)
    }
}

internal fun clockTime(context: Context, at: Long): String =
    DateFormat.getTimeFormat(context).format(Date(at)).replace('\u202f', ' ')

@Composable
fun SkyIcon(sky: Weather.Sky?, size: Dp) = Canvas(Modifier.size(size)) { drawSky(sky) }

/** Null draws an empty cloud: nothing is known. */
private fun DrawScope.drawSky(sky: Weather.Sky?) {
    val s = size.minDimension
    fun sun(c: Offset, r: Float) {
        repeat(8) {
            rotate(it * 45f, c) {
                drawLine(DeckArt.Ray, Offset(c.x + r * 1.35f, c.y), Offset(c.x + r * 1.75f, c.y), s * 0.045f, StrokeCap.Round)
            }
        }
        drawCircle(Brush.verticalGradient(listOf(DeckArt.SunTop, DeckArt.SunLow), c.y - r, c.y + r), r, c)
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
    val white = Deck.Text
    val grey = DeckArt.Cloud
    when (sky) {
        Weather.Sky.Clear -> sun(Offset(s / 2, s / 2), s * 0.25f)
        Weather.Sky.PartlyCloudy -> {
            sun(Offset(s * 0.42f, s * 0.38f), s * 0.2f)
            cloud(s * 0.46f, white, grey)
        }
        Weather.Sky.Cloudy -> cloud(s * 0.28f, white, grey)
        Weather.Sky.Rain -> { cloud(s * 0.2f, white, grey); drops(Deck.Cyan, 0.16f) }
        Weather.Sky.Snow -> { cloud(s * 0.2f, white, grey); drops(white, 0.01f) }
        Weather.Sky.Storm -> { cloud(s * 0.2f, grey, DeckArt.CloudDark); drops(DeckArt.Ray, 0.2f) }
        Weather.Sky.Fog -> {
            cloud(s * 0.16f, white, grey)
            for (y in listOf(0.72f, 0.86f)) drawLine(grey, Offset(s * 0.2f, s * y), Offset(s * 0.9f, s * y), s * 0.05f, StrokeCap.Round)
        }
        null -> cloud(s * 0.28f, Deck.Track, DeckArt.CloudEmpty)
    }
}

// ---- Distances ----

internal fun odometerLabel(state: OdometerState) = when (state) {
    OdometerState.Ok -> "Software\nOdometer"
    OdometerState.Restarted -> "Odometer\nrestarted"
    OdometerState.Unavailable -> "Odometer\nunreadable"
    OdometerState.NotSaved -> "Odometer\nnot saved"
}

/** The second line is the moving time, or why nothing is being counted. */
internal fun tripLabel(state: TripState, gps: Drive.Gps, movingMs: Long, gap: Boolean = false): String {
    val minutes = movingMs / 60_000
    return when {
        state == TripState.Ready -> "Trip"
        state == TripState.Paused -> "Trip\npaused"
        gps != Drive.Gps.Live -> "Trip\nno GPS"
        // Until the trips page, one tap away, has told more.
        gap -> "Trip\nhas a gap"
        minutes < 60 -> "Trip\n$minutes min"
        else -> "Trip\n${minutes / 60} h ${"%02d".format(Locale.US, minutes % 60)}"
    }
}

@Composable
fun RideBar(modifier: Modifier, onTrip: () -> Unit) {
    // The text changes every 100 metres, the numbers behind it every second.
    val total by remember {
        derivedStateOf { if (Drive.odometer == OdometerState.Unavailable) "--" else rideDistance(Drive.totalMetres) }
    }
    val trip by remember { derivedStateOf { rideDistance(Drive.metres.toDouble()) } }
    val tripLabel by remember { derivedStateOf { tripLabel(Drive.trip, Drive.gps, Drive.movingMs, Drive.gap) } }
    val inside = Modifier.padding(horizontal = DeckSpace.XL.u)
    Row(modifier.deckPanel(DeckRadius.BAR.u), verticalAlignment = Alignment.CenterVertically) {
        DeckInfoRow(odometerLabel(Drive.odometer), total, Modifier.weight(1.12f).fillMaxHeight().then(inside), R.drawable.os_ic_road)
        Spacer(Modifier.size(DeckSize.LineStrong, DeckSize.ICON.u).background(Deck.Cyan))
        DeckInfoRow(
            tripLabel, trip,
            Modifier.weight(1f).fillMaxHeight().deckTap(deckShape(DeckRadius.BAR), label = "Open trips", onTap = onTrip).then(inside),
            R.drawable.os_ic_route
        )
    }
}
