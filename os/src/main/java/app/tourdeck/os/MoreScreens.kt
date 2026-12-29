package app.tourdeck.os

import android.media.AudioManager
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.tourdeck.os.design.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MusicScreen(modifier: Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Follow the phone's volume keys too.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                delay(1000)
            }
        }
    }
    fun set(to: Float) {
        volume = to
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (to * max).roundToInt(), 0)
    }
    BoxWithConstraints(modifier.deckPanel()) {
        // The picture gives way before the buttons do.
        val art = minOf(440.u, maxHeight - DeckSpace.XL.u * 2, maxWidth * 0.36f)
        Row(
            Modifier.fillMaxSize().padding(horizontal = DeckSpace.PAGE.u, vertical = DeckSpace.CARD.u),
            Arrangement.spacedBy(DeckSpace.PAGE.u), Alignment.CenterVertically
        ) {
            DeckArtwork(MediaHub.art, art, DeckRadius.PANEL)
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceEvenly) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SongText(DeckType.Display, Modifier.weight(1f))
                    LikeButton(DeckSize.TOUCH_PAGE.dp)
                }
                SongProgress(DeckType.Body)
                PlayerButtons(116.u.coerceAtLeast(DeckSize.TOUCH_PAGE.dp), Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeckText("Volume", DeckType.Label, Modifier.padding(end = DeckSpace.CARD.u))
                    DeckSlider(
                        volume, "Volume", Modifier.weight(1f), said = "${(volume * 100).roundToInt()} percent", onMove = ::set,
                        onDone = ::set
                    )
                }
            }
        }
    }
}

/** The way to everything that is not on the dashboard itself. */
@Composable
fun AppsScreen(modifier: Modifier, onOpen: (Destination) -> Unit) {
    // A new trip clears the numbers, so it takes a second tap.
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked) {
        if (asked) {
            delay(4000)
            asked = false
        }
    }
    val gap = Arrangement.spacedBy(DeckSpace.M.u)
    Column(modifier, gap) {
        Row(Modifier.weight(1f), gap) {
            val tile = Modifier.weight(1f).fillMaxHeight()
            Tile(Destination.SelfAuto, "Android Auto on this phone", tile, onOpen)
            Tile(Destination.Phone, "Contacts and dial pad", tile, onOpen)
        }
        Row(Modifier.weight(1f), gap) {
            val tile = Modifier.weight(1f).fillMaxHeight()
            Tile(Destination.Trips, "Past rides and stops", tile, onOpen)
            Tile(Destination.Fuel, "Fill-ups and mileage", tile, onOpen)
            DeckTile(
                R.drawable.os_ic_new, if (asked) "Tap again" else "New trip",
                if (asked) "Starts from 0 km" else "Saves this trip", tile
            ) {
                if (asked) {
                    TourDeckOs.host.resetTrip()
                    Drive.refreshTrip()
                }
                asked = !asked
            }
        }
    }
}

@Composable
private fun Tile(to: Destination, detail: String, modifier: Modifier, onOpen: (Destination) -> Unit) =
    DeckTile(to.icon, to.label, detail, modifier) { onOpen(to) }
