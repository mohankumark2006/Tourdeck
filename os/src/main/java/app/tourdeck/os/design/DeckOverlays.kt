package app.tourdeck.os.design

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// Both lie in the same window as the screen. A window of their own would bring Android's bars back over the dashboard.
// The screen behind has to say Modifier.deckBehind(true) meanwhile.

/** One question with two answers. Back, and a tap beside it, mean no. */
@Composable
fun DeckDialog(
    title: String, text: String, yes: String, no: String, modifier: Modifier = Modifier, onNo: () -> Unit, onYes: () -> Unit
) = Overlay(title, Alignment.Center, modifier, onNo) {
    Column(
        Modifier.padding(DeckSpace.XL.u).widthIn(max = 460.dp).fillMaxWidth().deckPanel()
            // Keeps taps on the dialog from closing it.
            .pointerInput(Unit) { detectTapGestures {} }.padding(DeckSpace.XL.u),
        Arrangement.spacedBy(DeckSpace.L.u)
    ) {
        DeckText(title, DeckType.Heading, Modifier.semantics { heading() }, lines = 3)
        // Long text scrolls; the answers always stay in view.
        DeckText(text, DeckType.Body, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Deck.TextSoft, 20)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(DeckSpace.M.u)) {
            DeckButton(no, Modifier.weight(1f).fillMaxHeight(), onTap = onNo)
            DeckButton(yes, Modifier.weight(1f).fillMaxHeight(), DeckKind.Primary, onTap = onYes)
        }
    }
}

/** More about something, or a few choices, from the lower edge. */
@Composable
fun DeckSheet(title: String, modifier: Modifier = Modifier, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Overlay(title, Alignment.BottomCenter, modifier, onClose) {
        val round = DeckRadius.PANEL.u
        val shape = RoundedCornerShape(topStart = round, topEnd = round)
        Column(
            // A strip of the screen behind always stays, to tap it away.
            Modifier.padding(top = DeckSize.TOUCH.dp).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = 480.dp).background(Deck.SurfaceLow, shape)
                .deckPanel(round, lit = false).pointerInput(Unit) { detectTapGestures {} }.padding(DeckSpace.CARD.u),
            Arrangement.spacedBy(DeckSpace.S.u)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeckText(title, DeckType.Heading, Modifier.weight(1f).semantics { heading() }, lines = 2)
                DeckButton("Close", onTap = onClose)
            }
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(DeckSpace.S.u), content = content)
        }
    }

@Composable
private fun Overlay(title: String, at: Alignment, modifier: Modifier, onClose: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Box(
        modifier.fillMaxSize().background(Deck.Scrim).pointerInput(onClose) { detectTapGestures { onClose() } }
            .semantics { paneTitle = title; dismiss { onClose(); true } },
        at, content = content
    )
}
