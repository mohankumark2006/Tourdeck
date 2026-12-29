package app.tourdeck.os

import android.media.AudioManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

@Composable
fun MusicScreen(modifier: Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var volume by remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Follow the phone's volume keys too.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                delay(1000)
            }
        }
    }
    Row(
        modifier.deckPanel().padding(horizontal = 60.u, vertical = 30.u), Arrangement.spacedBy(60.u),
        Alignment.CenterVertically
    ) {
        Artwork(440.u, 40.u)
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceEvenly) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SongText(52, 36, Modifier.weight(1f))
                LikeButton(56.dp)
            }
            SongProgress(28)
            PlayerButtons(116.u.coerceAtLeast(56.dp), Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeckText("Volume", 28, Modifier.padding(end = 24.u), Deck.TextSoft)
                Slider(
                    volume, {
                        volume = it
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0)
                    },
                    Modifier.weight(1f), valueRange = 0f..max.toFloat(),
                    colors = SliderDefaults.colors(inactiveTrackColor = Deck.Raised)
                )
            }
        }
    }
}

/** The way to everything that is not on the dashboard itself. */
@Composable
fun AppsScreen(
    modifier: Modifier, onSelfAuto: () -> Unit, onPhone: () -> Unit, onTrips: () -> Unit, onFuel: () -> Unit
) {
    // A new trip clears the numbers, so it takes a second tap.
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked) {
        if (asked) {
            delay(4000)
            asked = false
        }
    }
    val gap = 18.u
    Column(modifier, Arrangement.spacedBy(gap)) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(gap)) {
            AppTile(R.drawable.os_ic_car, "Self Auto", "Android Auto on this phone", Modifier.weight(1f), onSelfAuto)
            AppTile(R.drawable.os_ic_phone, "Phone", "Contacts and dial pad", Modifier.weight(1f), onPhone)
        }
        Row(Modifier.weight(1f), Arrangement.spacedBy(gap)) {
            AppTile(R.drawable.os_ic_route, "Trips", "Past rides and stops", Modifier.weight(1f), onTrips)
            AppTile(R.drawable.os_ic_fuel, "Fuel", "Fill-ups and mileage", Modifier.weight(1f), onFuel)
            AppTile(
                R.drawable.os_ic_new, if (asked) "Tap again" else "New trip",
                if (asked) "Starts from 0 km" else "Saves this trip", Modifier.weight(1f)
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
private fun AppTile(icon: Int, name: String, detail: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(38.u)).clickable(onClick = onClick).deckPanel()
            .padding(20.u),
        Arrangement.Center, Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, Modifier.size(96.u), Deck.Cyan)
        DeckText(name, 40, Modifier.padding(top = 14.u), weight = FontWeight.SemiBold)
        DeckText(detail, 26, color = Deck.TextSoft)
    }
}
