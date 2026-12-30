package app.tourdeck.os.design

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tourdeck.os.R

/** What a message means. Each has its own icon as well as its own colour. */
enum class DeckTone(val color: Color, val icon: Int) {
    Neutral(Deck.TextSoft, R.drawable.os_ic_info),
    Good(Deck.Cyan, R.drawable.os_ic_check),
    Warning(Deck.Warning, R.drawable.os_ic_warning),
    Error(Deck.Error, R.drawable.os_ic_warning)
}

/** A short state in a small capsule. */
@Composable
fun DeckBadge(text: String, tone: DeckTone = DeckTone.Neutral, modifier: Modifier = Modifier) {
    val shape = deckShape(DeckRadius.CONTROL)
    Row(
        modifier.background(Deck.SurfaceLow, shape).border(DeckSize.Line, tone.color.copy(alpha = 0.6f), shape)
            .padding(horizontal = DeckSpace.M.u, vertical = DeckSpace.XS.u),
        Arrangement.spacedBy(DeckSpace.XS.u), Alignment.CenterVertically
    ) {
        Icon(painterResource(tone.icon), null, Modifier.size(DeckSize.ICON_SMALL.u), tone.color)
        DeckText(text, DeckType.Label, Modifier.weight(1f, fill = false), tone.color, 2)
    }
}

/** Turns while something is really going on. With animations off it is a still, open ring. */
@Composable
fun DeckSpinner(size: Dp, modifier: Modifier = Modifier, color: Color = Deck.Cyan) {
    val turn = if (DeckMotion.reduced) null else rememberInfiniteTransition(label = "spinner")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "turn")
    // Only the finished layer turns; nothing is composed or drawn again.
    Canvas(modifier.size(size).graphicsLayer { rotationZ = turn?.value ?: 0f }) {
        val line = this.size.minDimension * 0.11f
        val inset = line / 2
        val round = androidx.compose.ui.geometry.Size(this.size.width - line, this.size.height - line)
        val at = androidx.compose.ui.geometry.Offset(inset, inset)
        drawArc(Deck.Track, 0f, 360f, false, at, round, style = Stroke(line))
        drawArc(color, -90f, 100f, false, at, round, style = Stroke(line, cap = StrokeCap.Round))
    }
}

/** A page or panel that has nothing to show: still loading, empty, or failed. Says why, and what helps. */
@Composable
fun DeckMessage(
    title: String, modifier: Modifier = Modifier, detail: String = "", icon: Int? = null,
    tone: DeckTone = DeckTone.Neutral, loading: Boolean = false, action: String? = null, onAction: () -> Unit = {}
) = Column(
    modifier.padding(DeckSpace.CARD.u).semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(DeckSpace.S.u, Alignment.CenterVertically), Alignment.CenterHorizontally
) {
    if (loading) DeckSpinner(DeckSize.ICON_LARGE.u)
    else Icon(
        painterResource(icon ?: tone.icon), null, Modifier.size(DeckSize.ICON_LARGE.u),
        if (tone == DeckTone.Neutral) Deck.Cyan else tone.color
    )
    DeckText(title, DeckType.Title, color = if (tone == DeckTone.Neutral) Deck.Text else tone.color, lines = 2, align = TextAlign.Center)
    if (detail.isNotEmpty()) DeckText(detail, DeckType.Label, lines = 3, align = TextAlign.Center)
    if (action != null) DeckButton(action, Modifier.padding(top = DeckSpace.XS.u), onTap = onAction)
}

@Composable
fun DeckSectionHeader(text: String, modifier: Modifier = Modifier) = DeckText(
    text, DeckType.Label, modifier.padding(horizontal = DeckSpace.S.u, vertical = DeckSpace.XS.u).semantics { heading() }, Deck.Cyan, 2
)

/** A name and its value. On a narrow screen the name gives way; a number is never cut. */
@Composable
fun DeckInfoRow(label: String, value: String, modifier: Modifier = Modifier, icon: Int? = null) = Row(
    modifier, Arrangement.spacedBy(DeckSpace.L.u), Alignment.CenterVertically
) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(62.u), Deck.Text)
    DeckText(label, DeckType.Label, Modifier.weight(1f), lines = 2)
    DeckText(value, DeckType.Number, align = TextAlign.End)
}

/** One line of a list: a name with something about it. */
@Composable
fun DeckListRow(title: String, detail: String, modifier: Modifier = Modifier, tapLabel: String? = null, onTap: () -> Unit) {
    val shape = deckShape(DeckRadius.CONTROL)
    Column(
        modifier.fillMaxWidth().heightIn(min = DeckSize.TOUCH_PAGE.dp).background(Deck.Raised, shape)
            .deckTap(shape, label = tapLabel, onTap = onTap).padding(horizontal = DeckSpace.CARD.u, vertical = DeckSpace.S.u),
        Arrangement.Center
    ) {
        DeckText(title, DeckType.Title, lines = 2)
        if (detail.isNotEmpty()) DeckText(detail, DeckType.Label, lines = 2)
    }
}

/** A number and its small unit, on one line. */
@Composable
fun DeckNumber(
    value: String, unit: String, modifier: Modifier = Modifier, style: DeckStyle = DeckType.Number, color: Color = style.color
) = Row(modifier) {
    DeckText(value, style, Modifier.alignByBaseline(), color)
    if (unit.isNotEmpty()) DeckText(unit, DeckType.Body, Modifier.alignByBaseline().padding(start = DeckSpace.S.u), color)
}

/** A big square to go somewhere: an icon, a name and a word about it. */
@Composable
fun DeckTile(icon: Int, name: String, detail: String, modifier: Modifier = Modifier, onTap: () -> Unit) =
    DeckCard(modifier, onTap = onTap) {
        Column(
            Modifier.fillMaxSize().padding(DeckSpace.L.u), Arrangement.Center, Alignment.CenterHorizontally
        ) {
            Icon(painterResource(icon), null, Modifier.size(DeckSize.ICON_TILE.u), Deck.Cyan)
            DeckText(name, DeckType.Heading, Modifier.padding(top = DeckSpace.S.u), lines = 2, align = TextAlign.Center)
            DeckText(detail, DeckType.Label, lines = 2, align = TextAlign.Center)
        }
    }

// ---- Media ----

@Composable
fun DeckArtwork(art: Bitmap?, size: Dp, radius: Int = DeckRadius.CONTROL) {
    val picture = remember(art) { art?.asImageBitmap() }
    Box(Modifier.size(size).clip(deckShape(radius)).background(Deck.Raised), Alignment.Center) {
        if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(R.drawable.os_ic_music), null, Modifier.size(size / 2), Deck.Cyan)
    }
}

@Composable
fun DeckPlayerButtons(
    playing: Boolean, size: Dp, modifier: Modifier = Modifier, enabled: Boolean = true, previous: Boolean = true,
    next: Boolean = true, onPrevious: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit
) = Row(modifier, Arrangement.SpaceEvenly, Alignment.CenterVertically) {
    DeckIconButton(R.drawable.os_ic_previous, "Previous", size = size, enabled = enabled && previous, onTap = onPrevious)
    DeckIconButton(
        if (playing) R.drawable.os_ic_pause else R.drawable.os_ic_play, if (playing) "Pause" else "Play", size = size,
        kind = DeckIconKind.Ring, enabled = enabled, onTap = onPlayPause
    )
    DeckIconButton(R.drawable.os_ic_next, "Next", size = size, enabled = enabled && next, onTap = onNext)
}
