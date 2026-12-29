package app.tourdeck.os

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

private const val START = 141f
private const val SWEEP = 258f
/** The end of the dial. Faster is still shown as a number. */
internal const val DIAL_KMH = 160f
private const val MAJOR = 8
private const val MINOR = 4

/** The gauge. [speed] is null while GPS has none to give; [hint] then says why. */
@Composable
fun Speedometer(speed: Int?, hint: String, modifier: Modifier = Modifier) {
    val share = animateFloatAsState(
        ((speed ?: 0) / DIAL_KMH).coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "speed"
    )
    Box(
        modifier.clearAndSetSemantics {
            contentDescription = if (speed == null) "Speed unknown. $hint" else "$speed kilometres per hour"
        },
        Alignment.TopCenter
    ) {
        Dial(Modifier.fillMaxSize())
        // Only this layer is drawn again while the speed changes; the number itself changes once a second at most.
        Canvas(Modifier.fillMaxSize()) { drawSpeed(share.value) }
        val side = 490
        SpeedDigits(
            speed?.toString() ?: "--", if (speed == null) Deck.Off else Deck.Text,
            // Three digits are a little smaller, to stay clear of the ticks.
            if ((speed ?: 0) < 100) Modifier.offset(y = (side * 0.315f).toInt().u).size(300.u, 126.u)
            else Modifier.offset(y = (side * 0.335f).toInt().u).size(300.u, 106.u)
        )
        if (speed != null) DeckText(
            "km/h", 38, Modifier.offset(y = (side * 0.645f).toInt().u), italic = true
        ) else DeckText(
            hint, 27, Modifier.offset(y = (side * 0.655f).toInt().u).fillMaxWidth(0.6f), Deck.Warning,
            FontWeight.SemiBold, 2, TextAlign.Center
        )
    }
}

/** Everything that never moves, kept as one finished layer. */
@Composable
private fun Dial(modifier: Modifier) {
    Spacer(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        val dark = Brush.radialGradient(
            0f to Color(0xFF02080C), 0.72f to Color(0xFF02070B), 0.95f to Color(0xFF04141C), 1f to Color.Transparent,
            center = c, radius = r
        )
        val foot = Brush.radialGradient(
            listOf(Color(0x6600B8D9), Color.Transparent), Offset(c.x, c.y + r), r * 0.62f
        )
        val ring = Brush.verticalGradient(
            0f to Deck.Cyan, 0.3f to Deck.Edge, 0.7f to Deck.Edge.copy(alpha = 0.5f), 0.9f to Deck.Cyan, 1f to Color.White
        )
        val rock = Brush.verticalGradient(
            listOf(Color(0xFF17485A), Color(0xFF061C26), Color.Transparent), c.y + r * 0.58f, c.y + r * 0.86f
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
                listOf(Color(0xFF0A3240), Color(0xFF0B5A7C), Color(0xFF0C7FB0)), Offset(c.x, c.y - r), Offset(c.x + r, c.y + r)
            ))
            clipPath(inside) {
                drawPath(mountain, rock)
                drawPath(facets, Deck.Cyan, alpha = 0.18f, style = Stroke(r * 0.005f))
                glowingLine(ridge, along, r * 0.006f, 0.8f)
            }
        }
    })
}

private fun DrawScope.dialArc(c: Offset, r: Float, sweep: Float, brush: Brush, width: Float = 0.125f, alpha: Float = 1f) {
    val at = r * 0.862f
    drawArc(
        brush, START, sweep, false, Offset(c.x - at, c.y - at), Size(at * 2, at * 2), alpha, Stroke(r * width)
    )
}

private fun DrawScope.drawSpeed(share: Float) {
    val r = size.minDimension / 2
    val c = center
    if (share > 0.002f) {
        val cyan = Brush.radialGradient(
            0.78f to Color(0xFF00C2E8), 0.9f to Deck.Cyan, 1f to Color(0xFF7CF6FF), center = c, radius = r * 0.93f
        )
        dialArc(c, r, SWEEP * share, cyan, 0.2f, 0.12f)
        dialArc(c, r, SWEEP * share, cyan)
    }
    for (i in 0..MAJOR * MINOR) {
        val major = i % MINOR == 0
        val reached = i <= share * MAJOR * MINOR
        rotate(START + SWEEP * i / (MAJOR * MINOR), c) {
            if (major) {
                drawLine(if (reached) Color.White else Color(0xFF9CC7D6), Offset(c.x + r * 0.8f, c.y), Offset(c.x + r * 0.925f, c.y), r * 0.013f)
                drawLine(Deck.Cyan, Offset(c.x + r * 0.705f, c.y), Offset(c.x + r * 0.775f, c.y), r * 0.011f, alpha = 0.75f)
            } else {
                drawLine(if (reached) Color(0x55003A4A) else Color(0x66021018), Offset(c.x + r * 0.8f, c.y), Offset(c.x + r * 0.925f, c.y), r * 0.008f)
            }
        }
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

/**
 * The wide slanted digits of the design. Drawn, because no font on every phone has them; each digit is as wide as
 * the next, so the number does not jump about.
 */
@Composable
fun SpeedDigits(text: String, color: Color, modifier: Modifier) {
    Spacer(modifier.drawWithCache {
        val h = size.height
        val cell = CELL * h
        val gap = 0.1f * h
        val width = text.length * cell + (text.length - 1) * gap
        val lean = LEAN * h
        val lines = Path()
        val sharp = Path()
        text.forEachIndexed { i, char ->
            val x = (size.width - width) / 2 + i * (cell + gap)
            DIGITS[char].orEmpty().forEachIndexed { number, stroke ->
                // The upper left of a 5 is square, or it would be an S.
                val into = if (char == '5' && number == 0) sharp else lines
                val closed = stroke.size > 2 && stroke.first() == stroke.last()
                stroke.dropLast(if (closed) 1 else 0).forEachIndexed { n, (px, py) ->
                    val at = Offset(x + px * h, py * h)
                    if (n == 0) into.moveTo(at.x, at.y) else into.lineTo(at.x, at.y)
                }
                if (closed) into.close()
            }
        }
        // Leans around the middle, so the number stays centred.
        val slant = Matrix().apply {
            values[Matrix.SkewX] = -LEAN
            values[Matrix.TranslateX] = lean / 2
        }
        val style = Stroke(THICK * h, pathEffect = PathEffect.cornerPathEffect(0.17f * h))
        onDrawBehind {
            drawContext.canvas.save()
            drawContext.canvas.concat(slant)
            drawPath(lines, color, style = style)
            drawPath(sharp, color, style = Stroke(THICK * h))
            drawContext.canvas.restore()
        }
    })
}

private const val CELL = 0.8f
private const val THICK = 0.2f
private const val LEAN = 0.2f
private const val L = 0.1f
private const val R = 0.7f
private const val T = 0.1f
private const val M = 0.49f
private const val B = 0.9f

private val DIGITS: Map<Char, List<List<Pair<Float, Float>>>> = mapOf(
    '0' to listOf(listOf(0.4f to T, R to T, R to B, L to B, L to T, 0.4f to T)),
    '1' to listOf(listOf(0.18f to T, 0.48f to T, 0.48f to 1f)),
    '2' to listOf(listOf(0.02f to T, R to T, R to M, L to M, L to B, 0.8f to B)),
    '3' to listOf(listOf(0.02f to T, R to T, R to B, 0f to B), listOf(0.18f to M, R to M)),
    '4' to listOf(listOf(L to 0f, L to 0.62f, 0.8f to 0.62f), listOf(0.6f to 0.3f, 0.6f to 1f)),
    '5' to listOf(listOf(0.78f to T, L to T, L to 0.5f), listOf(0f to M, R to M, R to B, 0f to B)),
    '6' to listOf(listOf(0.74f to T, L to T, L to B, R to B, R to M, L to M)),
    '7' to listOf(listOf(0f to T, 0.74f to T, 0.3f to 1f)),
    '8' to listOf(
        listOf(0.4f to T, 0.67f to T, 0.67f to M, 0.13f to M, 0.13f to T, 0.4f to T),
        listOf(0.4f to M, R to M, R to B, L to B, L to M, 0.4f to M)
    ),
    '9' to listOf(listOf(0.06f to B, R to B, R to T, L to T, L to M, R to M)),
    '-' to listOf(listOf(0.12f to M, 0.68f to M))
)
