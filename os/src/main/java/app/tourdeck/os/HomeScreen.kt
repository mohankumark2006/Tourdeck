package app.tourdeck.os

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/** Logo on the left, the state of the phone on the right. */
@Composable
fun Header(modifier: Modifier) {
    Row(modifier.padding(start = 72.u, end = 44.u), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.os_mark), null, Modifier.height(58.u))
        Spacer(
            Modifier.padding(horizontal = 26.u).size(24.u, 60.u).drawBehind {
                drawLine(Deck.Cyan, Offset(size.width, 0f), Offset(size.width * 0.15f, size.height), 1.5.dp.toPx())
            }
        )
        Image(painterResource(R.drawable.os_wordmark), "TOUR DECK OS", Modifier.height(32.u))
        Spacer(Modifier.weight(1f))
        StatusIcons()
        Spacer(Modifier.padding(horizontal = 30.u).size(1.dp, 40.u).background(Deck.Off))
        Clock()
    }
}

@Composable
private fun StatusIcons() {
    val bluetooth = SystemStatus.bluetooth
    val gps = Drive.gps
    Row(horizontalArrangement = Arrangement.spacedBy(38.u)) {
        StatusIcon(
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
        StatusIcon(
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
        StatusIcon(
            R.drawable.os_ic_pin,
            when (gps) {
                Drive.Gps.NotAllowed -> "Location not allowed"
                Drive.Gps.Off -> "Location off"
                Drive.Gps.Searching -> "Searching for GPS"
                Drive.Gps.Lost -> "GPS signal lost"
                Drive.Gps.Live -> "GPS working"
            },
            when (gps) {
                Drive.Gps.NotAllowed, Drive.Gps.Off -> Deck.Off
                Drive.Gps.Searching, Drive.Gps.Lost -> Deck.Warning
                Drive.Gps.Live -> Deck.Text
            }, gps == Drive.Gps.NotAllowed || gps == Drive.Gps.Off
        )
    }
}

/** Grey and crossed out means off: colour alone is hard to read in the sun. */
@Composable
private fun StatusIcon(icon: Int, label: String, color: Color, off: Boolean) {
    Icon(
        painterResource(icon), label,
        Modifier.size(46.u).then(if (!off) Modifier else Modifier.drawBehind {
            drawLine(Deck.TextSoft, Offset(size.width * 0.1f, size.height * 0.1f),
                Offset(size.width * 0.9f, size.height * 0.9f), 1.5.dp.toPx())
        }),
        color
    )
}

@Composable
private fun Clock() {
    // "10:24 AM" with small letters, or "10:24" where the phone uses 24 hours.
    val time = SystemStatus.time.replace('\u202f', ' ')
    Row {
        DeckText(time.substringBefore(' '), 42, Modifier.alignByBaseline(), weight = FontWeight.SemiBold)
        val half = time.substringAfter(' ', "")
        if (half.isNotEmpty()) DeckText(
            half.uppercase(), 30, Modifier.alignByBaseline().padding(start = 10.u)
        )
    }
}

@Composable
fun Rail(current: Screen, modifier: Modifier, onPick: (Screen) -> Unit) {
    Column(
        modifier.deckPanel(50.u).padding(vertical = 14.u), Arrangement.SpaceEvenly, Alignment.CenterHorizontally
    ) {
        Screen.entries.filter { it.inRail }.forEach { item ->
            val selected = item == current || (item == Screen.Apps && current == Screen.Phone)
            val edge by animateColorAsState(if (selected) Deck.Cyan else Color.Transparent, tween(180), label = "edge")
            val fill by animateColorAsState(
                if (selected) Deck.Cyan.copy(alpha = 0.14f) else Color.Transparent, tween(180), label = "fill"
            )
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp)
                    .selectable(selected, role = Role.Tab, onClick = { onPick(item) }),
                Alignment.Center
            ) {
                val shape = RoundedCornerShape(30.u)
                Box(
                    Modifier.size(min(min(maxWidth, maxHeight - 4.dp), 104.u.coerceAtLeast(DeckLayout.TOUCH.dp)))
                        .clip(shape).background(fill).border(2.dp, edge, shape),
                    Alignment.Center
                ) { Icon(painterResource(item.icon), item.label, Modifier.size(56.u), Color.White) }
            }
        }
    }
}
