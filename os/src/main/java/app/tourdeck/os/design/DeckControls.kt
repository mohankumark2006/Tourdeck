package app.tourdeck.os.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.tourdeck.os.R

/** What a button is for. A screen has one [Primary] at most. */
enum class DeckKind { Primary, Secondary, Call, HangUp }

@Composable
fun DeckButton(
    label: String, modifier: Modifier = Modifier, kind: DeckKind = DeckKind.Secondary, icon: Int? = null,
    enabled: Boolean = true, loading: Boolean = false, onTap: () -> Unit
) {
    val shape = deckShape(DeckRadius.CONTROL)
    val (fill, line, ink) = when {
        !enabled -> Triple(Deck.Surface, Deck.Track, Deck.Off)
        kind == DeckKind.Primary -> Triple(Deck.Cyan, Deck.Cyan, Deck.OnCyan)
        kind == DeckKind.Call -> Triple(Deck.Good, Deck.Good, Deck.Text)
        kind == DeckKind.HangUp -> Triple(Deck.Refuse, Deck.Refuse, Deck.Text)
        else -> Triple(Deck.Raised, Deck.Edge, Deck.Text)
    }
    Row(
        modifier.heightIn(min = DeckSize.TOUCH.dp).widthIn(min = DeckSize.TOUCH.dp).background(fill, shape)
            .border(DeckSize.Line, line, shape).deckTap(shape, enabled && !loading, onTap = onTap)
            .semantics { if (loading) stateDescription = "Loading" }
            .padding(horizontal = DeckSpace.L.u, vertical = DeckSpace.XS.u),
        Arrangement.Center, Alignment.CenterVertically
    ) {
        if (loading) DeckSpinner(DeckSize.ICON_SMALL.u, Modifier.padding(end = DeckSpace.S.u), ink)
        else if (icon != null) Icon(
            painterResource(icon), null, Modifier.padding(end = if (label.isEmpty()) 0.dp else DeckSpace.S.u).size(DeckSize.ICON.u), ink
        )
        DeckText(label, DeckType.Button, color = ink, lines = 3, align = TextAlign.Center)
    }
}

/** How an icon button looks: only the icon, the ringed main one, or a small panel over the map. */
enum class DeckIconKind { Plain, Ring, Raised }

/** [label] is read aloud, so it says what the button does and not what it looks like. */
@Composable
fun DeckIconButton(
    icon: Int, label: String, modifier: Modifier = Modifier, size: Dp = DeckSize.TOUCH.dp,
    kind: DeckIconKind = DeckIconKind.Plain, iconSize: Dp = size * 0.62f, color: Color = Deck.Text,
    enabled: Boolean = true, onTap: () -> Unit
) {
    val shape = if (kind == DeckIconKind.Raised) deckShape(DeckRadius.CONTROL) else CircleShape
    val look = when (kind) {
        DeckIconKind.Plain -> Modifier
        DeckIconKind.Ring -> Modifier.background(Deck.Selected, shape)
            .border(DeckSize.LineStrong, if (enabled) Deck.Cyan else Deck.Off, shape)
        DeckIconKind.Raised -> Modifier.background(Deck.SurfaceLow, shape).border(DeckSize.Line, Deck.Edge, shape)
    }
    Box(modifier.size(size).then(look).deckTap(shape, enabled, onTap = onTap), Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(iconSize), if (enabled) color else Deck.Off)
    }
}

/** One place of the rail. The frame marks the chosen one, so it shows without colour too. */
@Composable
fun DeckRailItem(icon: Int, label: String, selected: Boolean, modifier: Modifier = Modifier, onPick: () -> Unit) {
    val edge by animateColorAsState(if (selected) Deck.Cyan else Color.Transparent, DeckMotion.quick(), label = "edge")
    val fill by animateColorAsState(if (selected) Deck.Selected else Color.Transparent, DeckMotion.quick(), label = "fill")
    val shape = deckShape(DeckRadius.ITEM)
    BoxWithConstraints(
        modifier.fillMaxWidth().padding(horizontal = 4.dp)
            .selectable(selected, null, deckIndication(shape), role = Role.Tab, onClick = onPick), Alignment.Center
    ) {
        Box(
            Modifier.size(min(min(maxWidth, maxHeight - 4.dp), 104.u.coerceAtLeast(DeckSize.TOUCH.dp)))
                .background(fill, shape).border(DeckSize.LineStrong, edge, shape),
            Alignment.Center
        ) { Icon(painterResource(icon), label, Modifier.size(56.u), Deck.Text) }
    }
}

/** On and off. The knob moves and gets a tick, so it does not depend on colour. */
@Composable
fun DeckToggle(
    label: String, on: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (Boolean) -> Unit
) {
    val at by animateFloatAsState(if (on) 1f else 0f, DeckMotion.quick(), label = "knob")
    val ink = if (enabled) Deck.Text else Deck.Off
    Row(
        modifier.heightIn(min = DeckSize.TOUCH.dp)
            .toggleable(on, null, deckIndication(deckShape(DeckRadius.CONTROL)), enabled, Role.Switch, onChange)
            .padding(horizontal = DeckSpace.S.u),
        Arrangement.spacedBy(DeckSpace.L.u), Alignment.CenterVertically
    ) {
        DeckText(label, DeckType.Body, Modifier.weight(1f), ink, 2)
        Canvas(Modifier.size(52.dp, 30.dp)) {
            val line = DeckSize.LineStrong.toPx()
            val r = size.height / 2
            val body = Size(size.width - line, size.height - line)
            drawRoundRect(if (on && enabled) Deck.Selected else Deck.Raised, Offset(line / 2, line / 2), body, CornerRadius(r))
            drawRoundRect(
                if (!enabled) Deck.Off else if (on) Deck.Cyan else Deck.Edge, Offset(line / 2, line / 2), body, CornerRadius(r),
                Stroke(line)
            )
            val c = Offset(r + (size.width - 2 * r) * at, r)
            drawCircle(if (!enabled) Deck.Off else if (on) Deck.Cyan else Deck.TextSoft, r * 0.62f, c)
            if (on) {
                val s = r * 0.28f
                drawLine(Deck.OnCyan, c + Offset(-s, 0f), c + Offset(-s * 0.2f, s * 0.8f), line, StrokeCap.Round)
                drawLine(Deck.OnCyan, c + Offset(-s * 0.2f, s * 0.8f), c + Offset(s, -s * 0.8f), line, StrokeCap.Round)
            }
        }
    }
}

/** One of a few. The chosen one has a tick and a thicker frame, so it shows without colour too. */
@Composable
fun DeckChoices(
    label: String, options: List<String>, chosen: Int, modifier: Modifier = Modifier, enabled: Boolean = true, onPick: (Int) -> Unit
) = Column(modifier, Arrangement.spacedBy(DeckSpace.XS.u)) {
    DeckText(label, DeckType.Body, Modifier.padding(horizontal = DeckSpace.S.u), if (enabled) Deck.Text else Deck.Off, 2)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics { contentDescription = label }.selectableGroup(),
        Arrangement.spacedBy(DeckSpace.S.u)
    ) {
        val shape = deckShape(DeckRadius.CONTROL)
        options.forEachIndexed { i, option ->
            val on = i == chosen
            Row(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = DeckSize.TOUCH.dp)
                    .background(if (on && enabled) Deck.Selected else Deck.Raised, shape)
                    .border(
                        if (on) DeckSize.LineStrong else DeckSize.Line,
                        if (!enabled) Deck.Track else if (on) Deck.Cyan else Deck.Edge, shape
                    )
                    .selectable(on, null, deckIndication(shape), enabled, Role.RadioButton) { onPick(i) }
                    .padding(horizontal = DeckSpace.S.u, vertical = DeckSpace.XS.u),
                Arrangement.Center, Alignment.CenterVertically
            ) {
                if (on) Icon(
                    painterResource(R.drawable.os_ic_check), null,
                    Modifier.padding(end = DeckSpace.XS.u).size(DeckSize.ICON_SMALL.u), if (enabled) Deck.Cyan else Deck.Off
                )
                DeckText(option, DeckType.Label, color = if (enabled) Deck.Text else Deck.Off, lines = 2, align = TextAlign.Center)
            }
        }
    }
}

/**
 * A line with a knob, from 0 to 1. [onMove] follows the finger, [onDone] comes once at the end. A [value] of null means
 * nobody knows it, and [enabled] false that it cannot be moved; then there is no knob.
 */
@Composable
fun DeckSlider(
    value: Float?, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, said: String? = null,
    onMove: (Float) -> Unit = {}, onDone: (Float) -> Unit
) {
    val live = enabled && value != null
    val share = (value ?: 0f).coerceIn(0f, 1f)
    val move by rememberUpdatedState(onMove)
    val done by rememberUpdatedState(onDone)
    val now by rememberUpdatedState(share)
    val source = remember { MutableInteractionSource() }
    val touch = if (!live) Modifier else Modifier
        .pointerInput(Unit) { detectTapGestures { done((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) {
            var last = 0f
            var before = 0f
            detectHorizontalDragGestures({ before = now; last = now }, { done(last) }, { move(before) }) { change, _ ->
                last = (change.position.x / size.width).coerceIn(0f, 1f)
                move(last)
            }
        }
        .onKeyEvent {
            val step = when (it.key) {
                Key.DirectionLeft -> -KEY_STEP
                Key.DirectionRight -> KEY_STEP
                else -> return@onKeyEvent false
            }
            if (it.type == KeyEventType.KeyDown) done((now + step).coerceIn(0f, 1f))
            true
        }
        .indication(source, deckIndication(deckShape(DeckRadius.CONTROL))).focusable(interactionSource = source)
    Canvas(
        modifier.fillMaxWidth().height(34.u).semantics {
            contentDescription = label
            if (said != null) stateDescription = said
            if (value != null) progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f)
            if (live) setProgress { done(it.coerceIn(0f, 1f)); true } else disabled()
        }.then(touch)
    ) {
        val y = size.height / 2
        val line = 4.dp.toPx()
        drawLine(Deck.Track, Offset(0f, y), Offset(size.width, y), line, StrokeCap.Round)
        if (value != null) {
            val end = Offset(size.width * share, y)
            drawLine(Deck.Cyan, Offset(0f, y), end, line * 2.6f, StrokeCap.Round, alpha = DeckGlow.HALO)
            drawLine(Deck.Cyan, Offset(0f, y), end, line, StrokeCap.Round)
            if (live) drawCircle(Deck.Text, line * 1.25f, end)
        }
    }
}

private const val KEY_STEP = 0.05f

/** [error] says in words what is wrong. The outline alone would not. */
@Composable
fun DeckTextField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: Int? = null,
    enabled: Boolean = true, error: String? = null, keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default, onClear: (() -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    val shape = deckShape(DeckRadius.CONTROL)
    val ink = if (enabled) Deck.Text else Deck.Off
    Column(modifier, Arrangement.spacedBy(DeckSpace.XS.u)) {
        BasicTextField(
            field, {
                val same = it.text == field.text
                field = it
                if (!same) onChange(it.text)
            },
            Modifier.fillMaxWidth().onFocusChanged {
                // New letters replace the old words. One more tap puts the cursor between them.
                if (it.isFocused && !focused) field = field.copy(selection = TextRange(0, field.text.length))
                focused = it.isFocused
            }.semantics {
                contentDescription = hint
                if (error != null) error(error)
            },
            enabled, textStyle = DeckType.Title.toTextStyle(ink), keyboardOptions = keyboard, keyboardActions = actions,
            singleLine = true, cursorBrush = SolidColor(Deck.Cyan),
            decorationBox = { text ->
                Row(
                    Modifier.heightIn(min = DeckSize.TOUCH_PAGE.dp).background(if (enabled) Deck.Raised else Deck.Surface, shape)
                        .border(
                            if (focused || error != null) DeckSize.LineStrong else DeckSize.Line,
                            when {
                                error != null -> Deck.Error
                                focused -> Deck.Cyan
                                enabled -> Deck.Edge
                                else -> Deck.Track
                            }, shape
                        ).padding(start = DeckSpace.CARD.u),
                    Arrangement.spacedBy(DeckSpace.M.u), Alignment.CenterVertically
                ) {
                    if (icon != null) Icon(painterResource(icon), null, Modifier.size(DeckSize.ICON.u), if (enabled) Deck.Cyan else Deck.Off)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) DeckText(hint, DeckType.Title, color = if (enabled) Deck.TextSoft else Deck.Off)
                        text()
                    }
                    if (onClear != null && value.isNotEmpty() && enabled) DeckIconButton(
                        R.drawable.os_ic_clear, "Clear", iconSize = DeckSize.ICON_SMALL.u, color = Deck.TextSoft, onTap = onClear
                    ) else Spacer(Modifier.width(DeckSpace.S.u))
                }
            }
        )
        if (error != null) DeckBadge(error, DeckTone.Error)
    }
}

/** A text field that looks for something: a glass in front, a cross to empty it, and the keyboard's search key. */
@Composable
fun DeckSearchField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, enabled: Boolean = true,
    onSearch: () -> Unit
) = DeckTextField(
    value, onChange, hint, modifier, R.drawable.os_ic_search, enabled,
    keyboard = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
    actions = KeyboardActions(onSearch = { onSearch() }), onClear = { onChange("") }
)

/** A state of the phone in the header. Crossed out means off: grey alone is hard to see in the sun. */
@Composable
fun DeckStatusIcon(icon: Int, label: String, color: Color, off: Boolean, modifier: Modifier = Modifier) = Icon(
    painterResource(icon), label,
    modifier.size(46.u).then(if (!off) Modifier else Modifier.drawBehind {
        drawLine(
            Deck.TextSoft, Offset(size.width * 0.1f, size.height * 0.1f), Offset(size.width * 0.9f, size.height * 0.9f),
            DeckSize.LineStrong.toPx()
        )
    }), color
)
