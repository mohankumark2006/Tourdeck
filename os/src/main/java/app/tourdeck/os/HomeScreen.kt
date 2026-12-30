package app.tourdeck.os

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.*

/** Logo on the left, the state of the phone on the right. */
@Composable
fun Header(modifier: Modifier, onBluetooth: () -> Unit) {
    Row(modifier.padding(start = 72.u, end = 44.u), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.os_mark), null, Modifier.height(58.u))
        Spacer(
            Modifier.padding(horizontal = DeckSpace.CARD.u).size(24.u, 60.u).drawBehind {
                drawLine(Deck.Cyan, Offset(size.width, 0f), Offset(size.width * 0.15f, size.height), DeckSize.LineStrong.toPx())
            }
        )
        Image(painterResource(R.drawable.os_wordmark), "TOUR DECK OS", Modifier.height(32.u))
        Spacer(Modifier.weight(1f))
        StatusIcons(onBluetooth)
        Spacer(Modifier.padding(horizontal = 30.u).size(DeckSize.Line, DeckSpace.XL.u).background(Deck.Off))
        Clock()
    }
}

@Composable
private fun StatusIcons(onBluetooth: () -> Unit) {
    val gps = Drive.gps
    Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.XL.u)) {
        BluetoothIcon(onBluetooth)
        val net = SystemStatus.net
        val online = SystemStatus.online
        DeckStatusIcon(
            if (net == SystemStatus.Net.Mobile) R.drawable.os_ic_cellular else R.drawable.os_ic_wifi,
            when {
                net == SystemStatus.Net.None -> "No network"
                !online -> "Network without internet"
                net == SystemStatus.Net.Mobile -> "Mobile internet"
                net == SystemStatus.Net.Wifi -> "Wi-Fi internet"
                else -> "Internet"
            },
            when {
                net == SystemStatus.Net.None -> Deck.Off
                !online -> Deck.Warning
                else -> Deck.Text
            }, net == SystemStatus.Net.None
        )
        DeckStatusIcon(
            R.drawable.os_ic_pin,
            when (gps) {
                Drive.Gps.NotAllowed -> "Location not allowed"
                Drive.Gps.Off -> "Location off"
                Drive.Gps.Searching -> "Searching for GPS"
                Drive.Gps.Weak -> "GPS signal weak"
                Drive.Gps.Lost -> "GPS signal lost"
                Drive.Gps.Live -> "GPS working"
            },
            when (gps) {
                Drive.Gps.NotAllowed, Drive.Gps.Off -> Deck.Off
                Drive.Gps.Searching, Drive.Gps.Weak, Drive.Gps.Lost -> Deck.Warning
                Drive.Gps.Live -> Deck.Text
            }, gps == Drive.Gps.NotAllowed || gps == Drive.Gps.Off
        )
    }
}

/** White: on. Cyan with a dot on each side: a device is connected. Crossed out: off or not there. */
@Composable
private fun BluetoothIcon(onTap: () -> Unit) {
    val now by BluetoothHub.now.collectAsState()
    val state = now.state
    // The icon keeps its place and size. Only the part that takes the tap is as large as a glove needs.
    Box(Modifier.size(46.u), Alignment.Center) {
        Box(
            Modifier.requiredSize(DeckSize.TOUCH.dp).deckTap(CircleShape, label = "Bluetooth details", onTap = onTap), Alignment.Center
        ) {
            DeckStatusIcon(
                R.drawable.os_ic_bluetooth, now.summary, bluetoothColor(state),
                state == BluetoothState.Off || state == BluetoothState.Unavailable,
                if (state != BluetoothState.Connected) Modifier else Modifier.drawBehind {
                    listOf(0.06f, 0.94f).forEach { drawCircle(Deck.Cyan, size.width * 0.065f, Offset(size.width * it, size.height / 2)) }
                }
            )
        }
    }
}

internal fun bluetoothColor(state: BluetoothState) = when (state) {
    BluetoothState.Connected -> Deck.Cyan
    BluetoothState.Off, BluetoothState.Unavailable, BluetoothState.Unknown -> Deck.Off
    BluetoothState.NotAllowed, BluetoothState.NoDevice -> Deck.Text
}

@Composable
private fun Clock() {
    // "10:24 AM" with small letters, or "10:24" where the phone uses 24 hours.
    val time = SystemStatus.time.replace('\u202f', ' ')
    DeckNumber(time.substringBefore(' '), time.substringAfter(' ', "").uppercase())
}

@Composable
fun Rail(current: Destination, modifier: Modifier, onPick: (Destination) -> Unit) {
    Column(
        modifier.deckPanel(DeckRadius.RAIL.u).padding(vertical = DeckSpace.S.u), Arrangement.SpaceEvenly,
        Alignment.CenterHorizontally
    ) {
        Destination.entries.forEach { item ->
            if (item.inRail) DeckRailItem(
                item.icon, item.label, item == current.railItem, Modifier.weight(1f)
            ) { onPick(item) }
        }
    }
}
