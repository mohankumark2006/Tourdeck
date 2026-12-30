package app.tourdeck.os

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.*

/** What is connected on the left, what helps on the right. Pairing and connecting stay with Android. */
@Composable
fun BluetoothScreen(now: BluetoothNow, modifier: Modifier, onAllow: () -> Unit) = Row(
    modifier, Arrangement.spacedBy(DeckSpace.M.u)
) {
    Connected(now, onAllow, Modifier.weight(0.55f).fillMaxHeight())
    Help(now, Modifier.weight(0.45f).fillMaxHeight())
}

@Composable
private fun Connected(now: BluetoothNow, onAllow: () -> Unit, modifier: Modifier) = Column(
    modifier.deckPanel().verticalScroll(rememberScrollState()).padding(DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.M.u)
) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DeckSpace.L.u)) {
        Icon(painterResource(R.drawable.os_ic_bluetooth), null, Modifier.size(DeckSize.ICON_LARGE.u), bluetoothColor(now.state))
        DeckText(now.summary, DeckType.Heading, lines = 2)
    }
    now.links.orEmpty().forEach { Device(it) }
    now.lost?.let {
        DeckText("${it.device.title} disconnected ${clockTime(context, it.at)}", DeckType.Label, color = Deck.Warning, lines = 2)
    }
    if (now.power == BluetoothPower.On && !now.allowed) {
        DeckText(
            "To show the names, Android asks you to allow “Nearby devices”. TOUR DECK only looks at what is connected. It does not " +
                "search for devices and does not use this for your location.",
            DeckType.Label, lines = 6
        )
        DeckButton("Show device names", Modifier.heightIn(min = DeckSize.TOUCH_PAGE.dp), onTap = onAllow)
    }
    if (now.output != SoundOutput.Unknown) DeckText("Music plays on: ${now.outputName}", DeckType.Label, color = Deck.Text, lines = 2)
}

/** A device and what it is connected for. A headset for calls alone does not look like one for music. */
@Composable
private fun Device(link: BluetoothLink) {
    val detail = listOfNotNull(
        link.kind.takeIf { link.name != null }, "Connected for: " + link.uses.joinToString { it.label }
    ).joinToString(" · ")
    Column(Modifier.clearAndSetSemantics { contentDescription = "${link.title}. $detail" }) {
        DeckText(link.title, DeckType.Title, lines = 2)
        DeckText(detail, DeckType.Label, lines = 2)
    }
}

@Composable
private fun Help(now: BluetoothNow, modifier: Modifier) = Column(
    modifier.deckPanel().verticalScroll(rememberScrollState()).padding(DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.M.u)
) {
    val context = LocalContext.current
    if (now.power != BluetoothPower.Missing) {
        DeckText("Pair, connect or switch Bluetooth in Android’s own settings.", DeckType.Label, lines = 3)
        DeckButton("Open Bluetooth settings", Modifier.heightIn(min = DeckSize.TOUCH_PAGE.dp), DeckKind.Primary) {
            context.tryOpen(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) || context.tryOpen(Intent(Settings.ACTION_SETTINGS))
        }
    }
    DeckText("If something is missing", DeckType.Title, lines = 2)
    listOf(
        "Paired is not connected. Switch the device on and tap it in Android’s settings.",
        "Connected, but no sound? Look there if “Media audio” is on for the device.",
        "Self Auto has its own connection. It is not listed here.",
    ).forEach { DeckText(it, DeckType.Label, lines = 4) }
}
