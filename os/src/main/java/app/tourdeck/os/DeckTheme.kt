package app.tourdeck.os

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The colours of TOUR DECK OS. */
object Deck {
    val Night = Color(0xFF010508)
    /** The lower edge of the background. */
    val Foot = Color(0xFF04202B)
    val Surface = Color(0xFF07131A)
    val SurfaceLow = Color(0xFF03090D)
    val Raised = Color(0xFF10222B)
    val Cyan = Color(0xFF00E5FF)
    val Edge = Color(0xFF2B7C93)
    val Text = Color.White
    val TextSoft = Color(0xFFA9BCC6)
    val Off = Color(0xFF4A5B64)
    val Warning = Color(0xFFFFB300)
    val Error = Color(0xFFFF5252)
    val Go = Color(0xFF1E8E4E)
}

/** Size of one pixel of the design, in dp. */
val LocalUnit = staticCompositionLocalOf { 0.485f }

val Int.u: Dp @Composable @ReadOnlyComposable get() = (this * LocalUnit.current).dp

private const val SMALLEST_TEXT = 11.5f
/** Height of the light at the bottom of the background, in design pixels. */
internal const val FOOT = 130

/** Text in design pixels. It follows the screen, not the phone's font size, or it would leave its panel. */
@Composable
fun DeckText(
    text: String, size: Int, modifier: Modifier = Modifier, color: Color = Deck.Text,
    weight: FontWeight = FontWeight.Medium, lines: Int = 1, align: TextAlign? = null, italic: Boolean = false
) {
    val sp = with(LocalDensity.current) { maxOf(size * LocalUnit.current, SMALLEST_TEXT).dp.toSp() }
    Text(
        text, modifier, color, fontSize = sp, lineHeight = sp * 1.15f, fontWeight = weight, letterSpacing = 0.sp, maxLines = lines,
        textAlign = align, overflow = TextOverflow.Ellipsis,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal
    )
}

fun Modifier.at(area: Area) = offset(area.x.dp, area.y.dp).size(area.width.dp, area.height.dp)

/** The dark glass of every panel: a thin cyan outline and a little light on the lower edge. */
@Composable
fun Modifier.deckPanel(radius: Dp = 38.u, filled: Boolean = true, lit: Boolean = true): Modifier = drawWithCache {
    val corner = CornerRadius(radius.toPx())
    val line = 1.dp.toPx()
    val fill = Brush.verticalGradient(listOf(Deck.Surface, Deck.SurfaceLow))
    val edge = Brush.verticalGradient(listOf(Deck.Edge, Deck.Edge.copy(alpha = 0.35f), Deck.Edge.copy(alpha = 0.8f)))
    // Only along the straight part of the edge.
    val bend = (radius.toPx() / size.width).coerceIn(0.05f, 0.45f)
    val shine = Brush.horizontalGradient(bend to Color.Transparent, 0.5f to Deck.Cyan, 1 - bend to Color.Transparent)
    val glow = Brush.verticalGradient(
        listOf(Color.Transparent, Deck.Cyan.copy(alpha = 0.10f)), size.height * 0.72f, size.height
    )
    onDrawBehind {
        if (filled) {
            drawRoundRect(fill, cornerRadius = corner)
            if (lit) drawRoundRect(glow, cornerRadius = corner)
        }
        drawRoundRect(
            edge, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), corner,
            style = Stroke(line)
        )
        if (lit) {
            drawRect(shine, Offset(0f, size.height - 1.5f * line), Size(size.width, 1.5f * line))
            drawRect(shine, Offset(0f, size.height - 4 * line), Size(size.width, 4 * line), alpha = 0.15f)
        }
    }
}

/** A line of light: the same path a few times, from wide and faint to thin and bright. */
fun DrawScope.glowingLine(path: Path, brush: Brush, width: Float, strength: Float = 1f) {
    drawPath(path, brush, alpha = 0.05f * strength, style = Stroke(width * 14))
    drawPath(path, brush, alpha = 0.08f * strength, style = Stroke(width * 8))
    drawPath(path, brush, alpha = 0.18f * strength, style = Stroke(width * 4))
    drawPath(path, brush, alpha = strength, style = Stroke(width))
}

/** The night behind the panels, with the waves of light of the design. Kept as one finished layer. */
@Composable
fun Modifier.deckBackground(): Modifier {
    val unit = LocalUnit.current
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val u = unit * density
        val sx = size.width / 1672f
        val base = size.height - 941 * u
        fun Path.wave(vararg p: Float, y0: Float = 0f) {
            moveTo(p[0] * sx, y0 + p[1] * u)
            for (i in 2 until p.size step 6) cubicTo(
                p[i] * sx, y0 + p[i + 1] * u, p[i + 2] * sx, y0 + p[i + 3] * u, p[i + 4] * sx, y0 + p[i + 5] * u
            )
        }
        val crest = Path().apply { wave(-10f, 122f, 420f, 118f, 700f, 122f, 860f, 104f, 990f, 86f, 1080f, 96f, 1186f, -4f) }
        val inner = Path().apply { wave(860f, 104f, 1000f, 104f, 1050f, 106f, 1100f, 62f, 1125f, 40f, 1150f, 26f, 1186f, -4f) }
        val sheet = Path().apply {
            addPath(inner)
            lineTo(size.width, -4f)
            lineTo(size.width, 104 * u)
            close()
        }
        val rule = Path().apply { wave(900f, 124f, 1200f, 128f, 1500f, 116f, 1680f, 124f) }
        val low = Path().apply { wave(-10f, 908f, 160f, 850f, 330f, 836f, 520f, 868f, 640f, 850f, 800f, 834f, 1160f, 870f, y0 = base) }
        val low2 = Path().apply { wave(440f, 930f, 800f, 860f, 960f, 900f, 1180f, 868f, 1380f, 832f, 1500f, 838f, 1690f, 826f, y0 = base) }
        fun fade(from: Float, mid: Float, to: Float) = Brush.horizontalGradient(
            from to Color.Transparent, mid to Deck.Cyan, to to Color.Transparent
        )
        val top = Brush.verticalGradient(listOf(Color(0xFF03131B), Color(0xFF020B10)), 0f, 122 * u)
        val foot = Brush.verticalGradient(listOf(Deck.Night, Deck.Foot), size.height - FOOT * u, size.height)
        val sheen = Brush.radialGradient(
            listOf(Color(0x4D00B8D9), Color.Transparent), Offset(1130 * sx, 20 * u), 200 * sx
        )
        onDrawBehind {
            drawRect(Deck.Night)
            drawRect(top, size = Size(size.width, 122 * u))
            drawPath(sheet, sheen)
            drawRect(foot, Offset(0f, size.height - FOOT * u), Size(size.width, FOOT * u))
            glowingLine(crest, fade(0f, 0.3f, 0.74f), 2 * u)
            glowingLine(inner, fade(0.5f, 0.63f, 0.74f), 2 * u, 0.8f)
            glowingLine(rule, fade(0.52f, 0.86f, 1f), 1.5f * u, 0.7f)
            glowingLine(low, fade(0f, 0.17f, 0.7f), 2 * u, 0.7f)
            glowingLine(low2, fade(0.3f, 0.76f, 1f), 2 * u, 0.7f)
        }
    }
}
