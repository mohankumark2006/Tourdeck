package app.tourdeck.os

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import app.tourdeck.os.design.*

/** Logo on the left, the state of the phone on the right. */
@Composable
fun Header(modifier: Modifier) {
    Row(modifier.padding(start = 72.u, end = 44.u), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.os_mark), null, Modifier.height(58.u))
        Spacer(
            Modifier.padding(horizontal = DeckSpace.CARD.u).size(24.u, 60.u).drawBehind {
                drawLine(Deck.Cyan, Offset(size.width, 0f), Offset(size.width * 0.15f, size.height), DeckSize.LineStrong.toPx())
            }
        )
        Image(painterResource(R.drawable.os_wordmark), "TOUR DECK OS", Modifier.height(32.u))
        Spacer(Modifier.weight(1f))
        StatusIcons()
        Spacer(Modifier.padding(horizontal = 30.u).size(DeckSize.Line, DeckSpace.XL.u).background(Deck.Off))
        Clock()
    }
}

@Composable
private fun StatusIcons() {
    val bluetooth = SystemStatus.bluetooth
    val gps = Drive.gps
    Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.XL.u)) {
        DeckStatusIcon(
            R.drawable.os_ic_bluetooth,
            when (bluetooth) {
                SystemStatus.Bluetooth.Off -> "Bluetooth off"
                SystemStatus.Bluetooth.On -> "Bluetooth on, no sound device"
                SystemStatus.Bluetooth.Connected -> "Bluetooth sound device connected"
            },
            when (bluetooth) {
                SystemStatus.Bluetooth.Off -> Deck.Off
                SystemStatus.Bluetooth.On -> Deck.Text
                SystemStatus.Bluetooth.Connected -> Deck.Cyan
            }, bluetooth == SystemStatus.Bluetooth.Off
        )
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
