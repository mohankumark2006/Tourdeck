package app.tourdeck.os.design

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke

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
