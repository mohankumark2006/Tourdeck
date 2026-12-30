package app.tourdeck.os

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.*

/** The connected device that Android has opened for calls. Whether the sound goes there is up to Android. */
internal val BluetoothNow.forCalls get() = links.orEmpty().firstOrNull { BluetoothUse.Calls in it.uses }

/**
 * It rings. Lies over the music and the weather, so that the speed and the next turn stay in view, and leaves the upper
 * edge to Android's own message.
 */
@Composable
fun IncomingCall(
    now: CallNow, headset: BluetoothLink?, modifier: Modifier, onAnswer: () -> Unit, onReject: () -> Unit, onPhone: () -> Unit
) {
    // A keyboard would hide the buttons.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { keyboard?.hide() }
    Column(
        modifier.semantics { paneTitle = now.summary }.deckPanel().pointerInput(Unit) {}.padding(DeckSpace.CARD.u),
        Arrangement.spacedBy(DeckSpace.S.u)
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive },
            // Low, because Android's own message reaches over the upper corner.
            Arrangement.spacedBy(DeckSpace.XS.u, Alignment.Bottom)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(DeckSpace.S.u), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.os_ic_phone), null, Modifier.size(DeckSize.ICON_SMALL.u), Deck.Cyan)
                DeckText(now.summary, DeckType.Label, color = Deck.Cyan)
            }
            DeckText(now.who, DeckType.Heading, lines = 2)
            // Room for what matters more then.
            now.caller?.takeIf { it.name != null && !now.stuck }?.let { DeckText(it.number, DeckType.Body, color = Deck.TextSoft) }
            hint(now)?.let { DeckText(it, DeckType.Label, color = if (now.stuck) Deck.Warning else Deck.TextSoft, lines = 3) }
                ?: headset?.let { DeckText("Connected for calls: ${it.title}", DeckType.Label, lines = 2) }
        }
        if (now.stuck) DeckButton("Phone app", Modifier.fillMaxWidth(), onTap = onPhone)
        BoxWithConstraints(Modifier.fillMaxWidth().height(maxOf(BUTTONS.dp, 118.u))) {
            val gap = DeckSpace.L.u
            // The word matters more than its picture, on a narrow screen and with large text.
            val word = (WORD * LocalDensity.current.fontScale.coerceIn(1f, DeckType.MOST_ON_DASHBOARD)).toInt()
            val pictures = (maxWidth - gap) / 2 >= (word + DeckSize.ICON + DeckSpace.S + 2 * DeckSpace.L).u
            // Apart from each other, so that a glove does not hit both.
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
                val half = Modifier.weight(1f).fillMaxHeight()
                if (now.canReject) DeckButton(
                    "Reject", half, DeckKind.HangUp, R.drawable.os_ic_hang_up.takeIf { pictures }, now.asked == null,
                    now.asked == CallWish.Reject, onReject
                )
                // What cannot be done here can be done there.
                if (!now.stuck && !(now.canReject && now.canAnswer)) DeckButton("Phone app", half, onTap = onPhone)
                if (now.canAnswer) DeckButton(
                    "Answer", half, DeckKind.Call, R.drawable.os_ic_phone.takeIf { pictures }, now.asked == null,
                    now.asked == CallWish.Answer, onAnswer
                )
            }
        }
    }
}

private fun hint(now: CallNow) = when {
    now.stuck -> "The phone did not react."
    !now.canAnswer -> "Answer in the phone app or with your headset."
    now.second && !now.canReject -> "To refuse it, use the phone app."
    !now.canReject -> "This Android lets only the phone app reject calls."
    else -> null
}

private const val BUTTONS = 60
/** Width of "Answer" in design pixels. */
private const val WORD = 128

/** A call is on, or has just ended. Takes the place of the weather for that time. */
@Composable
fun OngoingCall(now: CallNow, modifier: Modifier, onEnd: () -> Unit, onPhone: () -> Unit) = Row(
    modifier.deckPanel().pointerInput(Unit) {}.padding(DeckSpace.CARD.u, DeckSpace.S.u),
    Arrangement.spacedBy(DeckSpace.M.u), Alignment.CenterVertically
) {
    Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(DeckSpace.XS.u)) {
        DeckText(now.summary, DeckType.Label, color = if (now.talking) Deck.Cyan else Deck.TextSoft)
        // For a call that TOUR DECK did not see coming there is nothing to say about the other side.
        now.caller?.let { DeckText(it.title, DeckType.Title, lines = 2) }
        if (now.stuck) DeckText("The phone did not react", DeckType.Label, color = Deck.Warning, lines = 2)
    }
    if (now.talking) {
        if (now.canEnd && !now.stuck) DeckButton(
            "End", kind = DeckKind.HangUp, enabled = now.asked == null, loading = now.asked == CallWish.End, onTap = onEnd
        ) else DeckButton("Phone app", onTap = onPhone)
    }
}

/** Offers what is not switched on yet, with the reason first and Android's question only after a yes. */
@Composable
internal fun CallSetup(now: CallNow, canAskForCaller: Boolean, modifier: Modifier = Modifier, onCalls: () -> Unit, onCaller: () -> Unit) {
    val calls = now.state == CallState.NotAllowed || now.state != CallState.Unavailable && now.state != CallState.Unknown && !now.canAnswer
    val caller = !calls && now.state != CallState.Unavailable && now.state != CallState.Unknown && !now.tellsCaller && canAskForCaller
    if (calls) DeckListRow(
        "Show calls on the dashboard", "Off. Tap to see what it needs", modifier, "Set up", onTap = onCalls
    ) else if (caller) DeckListRow(
        "Show who is calling", "Off. Tap to see what it needs", modifier, "Set up", onTap = onCaller
    )
}

/** What the rider reads before Android asks. */
internal enum class CallQuestion(val title: String, val text: String) {
    Calls(
        "Show calls on the dashboard?",
        "Android will ask about “phone calls”. TOUR DECK uses it to see that a call comes in, and to answer or end it when " +
            "you tap. Your phone app stays your phone app."
    ),
    Caller(
        "Show who is calling?",
        "Android gives the number of a caller only together with access to the “call log”. TOUR DECK does not read your call " +
            "history. The number and name stay on the screen while the call lasts, and are not stored or sent. Without this you " +
            "still see that a call comes in."
    )
}

@Composable
internal fun CallQuestionDialog(question: CallQuestion, modifier: Modifier = Modifier, onNo: () -> Unit, onYes: () -> Unit) =
    DeckDialog(question.title, question.text, "Continue", "Not now", modifier, onNo, onYes)
