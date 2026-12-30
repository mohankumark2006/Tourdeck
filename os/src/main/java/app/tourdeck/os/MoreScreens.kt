package app.tourdeck.os

import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import app.tourdeck.os.design.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MusicScreen(modifier: Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    fun now() = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    var volume by remember { mutableFloatStateOf(now()) }
    // Follow the phone's volume keys, and headphones that bring a volume of their own.
    LifecycleStartEffect(context) {
        volume = now()
        val main = Handler(Looper.getMainLooper())
        val keys = object : ContentObserver(main) {
            override fun onChange(self: Boolean) { volume = now() }
        }
        val devices = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { volume = now() }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { volume = now() }
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, keys)
        audio.registerAudioDeviceCallback(devices, main)
        onStopOrDispose {
            context.contentResolver.unregisterContentObserver(keys)
            audio.unregisterAudioDeviceCallback(devices)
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
                    SongText(DeckType.Display, Modifier.weight(1f), explain = true)
                    LikeButton(DeckSize.TOUCH_PAGE.dp)
                    SourceButton()
                }
                SongProgress(DeckType.Body)
                PlayerButtons(116.u.coerceAtLeast(DeckSize.TOUCH_PAGE.dp), Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeckText("Volume", DeckType.Label, Modifier.padding(end = DeckSpace.CARD.u))
                    DeckSlider(
                        volume, "Volume", Modifier.weight(1f), said = "${(volume * 100).roundToInt()} percent", onMove = ::set,
                        onDone = ::set
                    )
                    // Follows the sound itself, not the list of connected devices.
                    val bluetooth by BluetoothHub.now.collectAsState()
                    if (bluetooth.output != SoundOutput.Unknown) DeckText(
                        bluetooth.outputName, DeckType.Label, Modifier.widthIn(max = 260.u).padding(start = DeckSpace.CARD.u), lines = 2
                    )
                }
            }
        }
    }
}

/** Which music app this is. With more than one, a tap shows the next one; none of them starts or stops by that. */
@Composable
private fun SourceButton() {
    val sources = MediaHub.sources
    val at = sources.indexOfFirst(MediaHub::isShown)
    if (at < 0) return
    val name = sources[at].name.ifEmpty { "Music app" }
    if (sources.size < 2) DeckText(name, DeckType.Label, Modifier.widthIn(max = 260.u).padding(start = DeckSpace.M.u))
    else DeckButton(
        "$name ${at + 1}/${sources.size}", Modifier.padding(start = DeckSpace.M.u).heightIn(min = DeckSize.TOUCH_PAGE.dp)
    ) { MediaHub.choose(sources[(at + 1) % sources.size]) }
}

internal val SelfAutoState.said get() = when (this) {
    SelfAutoState.Off -> "Android Auto on this phone"
    SelfAutoState.Starting -> "Starting Android Auto"
    SelfAutoState.Connected -> "Running. Tap to go back"
    SelfAutoState.Reconnecting -> "Reconnecting"
    SelfAutoState.Disconnected -> "Disconnected. Tap to start"
    SelfAutoState.ServerOff, SelfAutoState.Failed -> "Not connected. Tap to try again"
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
            val selfAuto by TourDeckOs.host.selfAuto.collectAsState()
            Tile(Destination.SelfAuto, selfAuto.said, tile, onOpen)
            Tile(Destination.Phone, "Contacts and dial pad", tile, onOpen)
        }
        Row(Modifier.weight(1f), gap) {
            val tile = Modifier.weight(1f).fillMaxHeight()
            Tile(Destination.Trips, "Past rides and stops", tile, onOpen)
            Tile(Destination.Fuel, "Fill-ups and mileage", tile, onOpen)
            DeckTile(
                R.drawable.os_ic_new, if (asked) "Tap again" else "New trip",
                when {
                    asked -> "Starts from ${rideDistance(0.0).replace(".0", "")}"
                    Drive.metres < 500 -> if (DistanceUnit.current == DistanceUnit.Miles) "Saves trips over 0.3 mi" else "Saves trips over 0.5 km"
                    else -> "Saves this trip"
                }, tile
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
