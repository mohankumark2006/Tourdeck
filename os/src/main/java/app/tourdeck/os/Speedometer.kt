package app.tourdeck.os

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleStartEffect
import app.tourdeck.os.design.*
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SIDE = 490
internal const val START = 141f
internal const val SWEEP = 258f
internal const val MAJOR = 8
internal const val MINOR = 4

/**
 * The gauge. [speed] is in [unit], and null while GPS has none to give; [hint] then says why. Past the end of the dial
 * the arc stays full and the number goes on.
 */
@Composable
fun Speedometer(speed: Int?, hint: String, modifier: Modifier = Modifier, unit: SpeedUnit = SpeedUnit.Kmh) {
    val shown = shownSpeed(speed, unit)
    Box(
        modifier.clearAndSetSemantics {
            contentDescription = if (speed == null) "Speed unknown. $hint" else "$speed ${unit.spoken}"
        },
        Alignment.TopCenter
    ) {
        Dial(Modifier.fillMaxSize())
        // Only this layer is drawn again while the speed changes, and the number when it is another one.
        Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
            val hand = Hand(size)
            onDrawBehind { hand.draw(this, (shown.value / unit.dial).coerceIn(0f, 1f)) }
        })
        Digits(shown, speed != null)
        if (speed != null) DeckText(
            unit.label, DeckType.Unit, Modifier.offset(y = (SIDE * 0.645f).toInt().u)
        ) else DeckText(
            hint, DeckType.Body, Modifier.offset(y = (SIDE * 0.655f).toInt().u).fillMaxWidth(0.6f), Deck.Warning, 2,
            TextAlign.Center
        )
    }
}

/**
 * What the hand and the number both show: the speed, reached in about half a second. It starts afresh, without gliding
 * through speeds that nobody rode, when the speed was unknown, the unit changes or the screen comes back.
 */
@Composable
private fun shownSpeed(speed: Int?, unit: SpeedUnit): State<Float> {
    var visit by remember { mutableIntStateOf(0) }
    LifecycleStartEffect(Unit) {
        visit++
        onStopOrDispose {}
    }
    val target = (speed ?: 0).toFloat()
    val shown = remember(unit, speed == null, visit) { Animatable(target) }
    LaunchedEffect(shown, target) { shown.animateTo(target, DeckMotion.gauge()) }
    return shown.asState()
}

@Composable
private fun BoxScope.Digits(shown: State<Float>, known: Boolean) {
    val number by remember(shown) { derivedStateOf { shown.value.roundToInt().coerceAtLeast(0) } }
    SpeedDigits(
        if (known) number.toString() else "--", if (known) Deck.Text else Deck.Off,
        // Three digits are a little smaller, to stay clear of the ticks.
        if (number < 100) Modifier.align(Alignment.TopCenter).offset(y = (SIDE * 0.315f).toInt().u).size(300.u, 126.u).graphicsLayer()
        else Modifier.align(Alignment.TopCenter).offset(y = (SIDE * 0.335f).toInt().u).size(300.u, 106.u).graphicsLayer()
    )
}

/** Everything that never moves, kept as one finished layer. */
@Composable
private fun Dial(modifier: Modifier) {
    Spacer(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        val dark = Brush.radialGradient(
            0f to DeckArt.DialMiddle, 0.72f to DeckArt.DialBody, 0.95f to DeckArt.DialRim, 1f to Color.Transparent,
            center = c, radius = r
        )
        val foot = Brush.radialGradient(
            listOf(DeckArt.Sheen.copy(alpha = 0.4f), Color.Transparent), Offset(c.x, c.y + r), r * 0.62f
        )
        val ring = Brush.verticalGradient(
            0f to Deck.Cyan, 0.3f to Deck.Edge, 0.7f to Deck.Edge.copy(alpha = 0.5f), 0.9f to Deck.Cyan, 1f to Deck.Text
        )
        val rock = Brush.verticalGradient(
            listOf(DeckArt.RockTop, DeckArt.RockLow, Color.Transparent), c.y + r * 0.58f, c.y + r * 0.86f
        )
        val ridge = Path().apply {
            RIDGE.forEachIndexed { i, (x, y) ->
                val p = Offset(c.x + x * r, c.y + y * r)
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
        }
        val mountain = Path().apply {
            addPath(ridge)
            lineTo(c.x + r * 0.5f, c.y + r * 0.86f)
            lineTo(c.x - r * 0.5f, c.y + r * 0.86f)
            close()
        }
        val facets = Path().apply {
            FACETS.forEach { (from, to) ->
                moveTo(c.x + from.first * r, c.y + from.second * r)
                lineTo(c.x + to.first * r, c.y + to.second * r)
            }
        }
        val inside = Path().apply { addOval(Rect(c, r * 0.95f)) }
        val along = Brush.horizontalGradient(
            0.12f to Color.Transparent, 0.5f to Deck.Cyan, 0.88f to Color.Transparent
        )
        onDrawBehind {
            drawCircle(dark, r, c)
            drawCircle(foot, r * 0.97f, c)
            for ((width, alpha) in listOf(0.05f to 0.06f, 0.025f to 0.14f, 0.007f to 0.9f)) {
                drawCircle(ring, r * 0.968f, c, alpha, Stroke(r * width))
            }
            dialArc(c, r, SWEEP, Brush.linearGradient(
                DeckArt.DialRest, Offset(c.x, c.y - r), Offset(c.x + r, c.y + r)
            ))
            clipPath(inside) {
                drawPath(mountain, rock)
                drawPath(facets, Deck.Cyan, alpha = 0.18f, style = Stroke(r * 0.005f))
                glowingLine(ridge, along, r * 0.006f, 0.8f)
            }
        }
    })
}

internal fun DrawScope.dialArc(c: Offset, r: Float, sweep: Float, brush: Brush, width: Float = 0.125f, alpha: Float = 1f) {
    val at = r * 0.862f
    drawArc(
        brush, START, sweep, false, Offset(c.x - at, c.y - at), Size(at * 2, at * 2), alpha, Stroke(r * width)
    )
}

/** Everything that moves. The colours and the places of the ticks are worked out once per size, not for every picture. */
internal class Hand(size: Size) {
    private val r = size.minDimension / 2
    private val c = size.center
    private val cyan = Brush.radialGradient(
        0.78f to DeckArt.DialInner, 0.9f to Deck.Cyan, 1f to DeckArt.DialOuter, center = c, radius = r * 0.93f
    )
    private val all = 0..MAJOR * MINOR
    private val majors = ticks(all.filter { it % MINOR == 0 }, 0.8f, 0.925f)
    private val notches = ticks(all.filter { it % MINOR != 0 }, 0.8f, 0.925f)
    private val marks = ticks(all.filter { it % MINOR == 0 }, 0.705f, 0.775f)

    /** The two ends of each tick, one after the other. */
    private fun ticks(which: List<Int>, from: Float, to: Float) = which.flatMap {
        val angle = Math.toRadians(START + SWEEP * it / (MAJOR * MINOR).toDouble())
        val x = cos(angle).toFloat() * r
        val y = sin(angle).toFloat() * r
        listOf(Offset(c.x + x * from, c.y + y * from), Offset(c.x + x * to, c.y + y * to))
    }

    fun draw(on: DrawScope, share: Float) = with(on) {
        if (share > 0.002f) {
            dialArc(c, r, SWEEP * share, cyan, 0.2f, 0.12f)
            dialArc(c, r, SWEEP * share, cyan)
        }
        val reached = (share * MAJOR * MINOR).toInt()
        val major = reached / MINOR + 1
        lines(majors, 0, major, Deck.Text, 0.013f)
        lines(majors, major, majors.size / 2, DeckArt.TickRest, 0.013f)
        lines(marks, 0, marks.size / 2, Deck.Cyan, 0.011f, 0.75f)
        val notch = reached - reached / MINOR
        lines(notches, 0, notch, DeckArt.NotchReached, 0.008f)
        lines(notches, notch, notches.size / 2, DeckArt.NotchRest, 0.008f)
    }

    private fun DrawScope.lines(ticks: List<Offset>, from: Int, to: Int, color: Color, width: Float, alpha: Float = 1f) {
        if (from < to) drawPoints(ticks.subList(from * 2, to * 2), PointMode.Lines, color, r * width, alpha = alpha)
    }
}

// The mountains of the design, as shares of the radius from the middle.
private val RIDGE = listOf(
    -0.64f to 0.80f, -0.52f to 0.75f, -0.44f to 0.76f, -0.32f to 0.66f, -0.26f to 0.69f, -0.17f to 0.63f,
    -0.12f to 0.65f, -0.04f to 0.59f, 0.0f to 0.57f, 0.05f to 0.62f, 0.12f to 0.655f, 0.17f to 0.64f, 0.25f to 0.71f,
    0.33f to 0.675f, 0.42f to 0.76f, 0.5f to 0.745f, 0.64f to 0.80f
)
private val FACETS = listOf(
    (0f to 0.57f) to (0.03f to 0.70f), (0.03f to 0.70f) to (-0.05f to 0.80f), (0.03f to 0.70f) to (0.10f to 0.80f),
    (-0.17f to 0.63f) to (-0.14f to 0.74f), (-0.14f to 0.74f) to (-0.22f to 0.82f), (0.17f to 0.64f) to (0.19f to 0.75f),
    (0.19f to 0.75f) to (0.28f to 0.82f), (-0.32f to 0.66f) to (-0.33f to 0.78f), (0.33f to 0.675f) to (0.35f to 0.79f)
)
