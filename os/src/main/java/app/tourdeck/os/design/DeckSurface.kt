package app.tourdeck.os.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import app.tourdeck.os.DeckSettings

// ---- Theme and text ----

private val LocalTextScale = staticCompositionLocalOf { 1f }

private val scheme = darkColorScheme(
    primary = Deck.Cyan, onPrimary = Deck.OnCyan, secondary = Deck.Edge, onSecondary = Deck.Text,
    background = Deck.Night, onBackground = Deck.Text, surface = Deck.Surface, onSurface = Deck.Text,
    onSurfaceVariant = Deck.TextSoft, outline = Deck.Edge, outlineVariant = Deck.Track, error = Deck.Error
)

/** Around every screen. [unit] is the size of one design pixel, from the layout. */
@Composable
fun DeckTheme(unit: Float = LocalUnit.current, content: @Composable () -> Unit) = MaterialTheme(scheme) {
    CompositionLocalProvider(LocalUnit provides unit) { DeckTextScale(DeckType.MOST_ON_DASHBOARD, content) }
}

/** Lets text follow the phone's text size or the one from Settings, whichever is larger, up to [most] times. */
@Composable
fun DeckTextScale(most: Float, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalTextScale provides
        maxOf(LocalConfiguration.current.fontScale, DeckSettings.textSize.value.scale).coerceIn(1f, most), content = content
)

@Composable
internal fun DeckStyle.toTextStyle(ink: Color = color, align: TextAlign? = null): TextStyle {
    val sp = with(LocalDensity.current) {
        (maxOf(size * LocalUnit.current, DeckType.SMALLEST) * LocalTextScale.current).dp.toSp()
    }
    return TextStyle(
        color = ink, fontSize = sp, lineHeight = sp * 1.15f, fontWeight = weight, letterSpacing = 0.sp,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontFeatureSettings = if (tabular) "tnum" else null, textAlign = align ?: TextAlign.Unspecified
    )
}

/** Give long names a second or third line where there is room; only what does not fit then ends in dots. */
@Composable
fun DeckText(
    text: String, style: DeckStyle, modifier: Modifier = Modifier, color: Color = style.color, lines: Int = 1,
    align: TextAlign? = null
) = Text(text, modifier, maxLines = lines, overflow = TextOverflow.Ellipsis, style = style.toTextStyle(color, align))

// ---- Touch, keyboard and remote ----

/** Lit while pressed, ringed while a keyboard or a handlebar remote is on it. */
private data class DeckIndication(private val shape: Shape) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = IndicationNode(interactionSource, shape)
}

private class IndicationNode(private val source: InteractionSource, private val shape: Shape) :
    Modifier.Node(), DrawModifierNode {
    private var pressed = false
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                when (it) {
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!pressed && !focused) return
        val outline = shape.createOutline(size, layoutDirection, this)
        if (pressed) drawOutline(outline, Deck.Pressed)
        if (focused) drawOutline(outline, Deck.Text, style = Stroke(DeckSize.LineFocus.toPx()))
    }
}

internal fun deckIndication(shape: Shape): IndicationNodeFactory = DeckIndication(shape)

/** Everything that can be tapped is tapped through this, so it all answers the same way. */
fun Modifier.deckTap(
    shape: Shape, enabled: Boolean = true, label: String? = null, role: Role? = Role.Button, onTap: () -> Unit
) = clickable(null, deckIndication(shape), enabled, label, role, onTap)

/** For what lies behind a dialog: neither a screen reader nor a keyboard may get there. */
fun Modifier.deckBehind(covered: Boolean) =
    if (covered) clearAndSetSemantics {}.focusProperties { canFocus = false } else this

// ---- Panels ----

/**
 * The dark glass of every panel: a thin cyan outline and a little light on the lower edge. It is a layer of its own, so
 * something new on one panel does not make Android record all the others again.
 */
@Composable
fun Modifier.deckPanel(radius: Dp = DeckRadius.PANEL.u, filled: Boolean = true, lit: Boolean = true): Modifier =
    graphicsLayer().drawWithCache {
        val corner = CornerRadius(radius.toPx())
        val line = DeckSize.Line.toPx()
        val fill = Brush.verticalGradient(listOf(Deck.Surface, Deck.SurfaceLow))
        val edge = Brush.verticalGradient(listOf(Deck.Edge, Deck.Edge.copy(alpha = 0.35f), Deck.Edge.copy(alpha = 0.8f)))
        // Only along the straight part of the edge.
        val bend = (radius.toPx() / size.width).coerceIn(0.05f, 0.45f)
        val shine = Brush.horizontalGradient(bend to Color.Transparent, 0.5f to Deck.Cyan, 1 - bend to Color.Transparent)
        val glow = Brush.verticalGradient(
            listOf(Color.Transparent, Deck.Cyan.copy(alpha = DeckGlow.PANEL)), size.height * 0.72f, size.height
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
                drawRect(shine, Offset(0f, size.height - 4 * line), Size(size.width, 4 * line), alpha = DeckGlow.PANEL_LINE)
            }
        }
    }

/** A panel with something in it. With [onTap] the whole card is one button. */
@Composable
fun DeckCard(
    modifier: Modifier = Modifier, radius: Int = DeckRadius.PANEL, tapLabel: String? = null, onTap: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) = Box(
    modifier.deckPanel(radius.u).then(if (onTap == null) Modifier else Modifier.deckTap(deckShape(radius), label = tapLabel, onTap = onTap)),
    content = content
)

/** A line of light: the same path a few times, from wide and faint to thin and bright. */
internal fun DrawScope.glowingLine(path: Path, brush: Brush, width: Float, strength: Float = 1f) =
    DeckGlow.Line.forEach { (wide, alpha) -> drawPath(path, brush, alpha = alpha * strength, style = Stroke(width * wide)) }

// ---- The night behind the panels ----

/** Height of the light at the bottom of the background, in design pixels. */
private const val FOOT = 130
private const val DESIGN_WIDTH = 1672f
private const val DESIGN_HEIGHT = 941

/** Draws the background of a window of [size] with the waves of light of the design. [u] is a design pixel. */
private fun backdrop(size: Size, u: Float): DrawScope.() -> Unit {
    val sx = size.width / DESIGN_WIDTH
    val base = size.height - DESIGN_HEIGHT * u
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
        from to Color.Transparent, mid to Deck.Cyan, to to Color.Transparent, endX = size.width
    )
    val top = Brush.verticalGradient(listOf(DeckArt.HeaderTop, DeckArt.HeaderLow), 0f, 122 * u)
    val foot = Brush.verticalGradient(listOf(Deck.Night, Deck.Foot), size.height - FOOT * u, size.height)
    val sheen = Brush.radialGradient(
        listOf(DeckArt.Sheen.copy(alpha = 0.3f), Color.Transparent), Offset(1130 * sx, 20 * u), 200 * sx
    )
    val lines = listOf(
        Line(crest, fade(0f, 0.3f, 0.74f), 2 * u, 1f), Line(inner, fade(0.5f, 0.63f, 0.74f), 2 * u, 0.8f),
        Line(rule, fade(0.52f, 0.86f, 1f), 1.5f * u, 0.7f), Line(low, fade(0f, 0.17f, 0.7f), 2 * u, 0.7f),
        Line(low2, fade(0.3f, 0.76f, 1f), 2 * u, 0.7f)
    )
    return {
        drawRect(Deck.Night, size = size)
        drawRect(top, size = Size(size.width, 122 * u))
        drawPath(sheet, sheen)
        drawRect(foot, Offset(0f, size.height - FOOT * u), Size(size.width, FOOT * u))
        lines.forEach { glowingLine(it.path, it.brush, it.width, it.strength) }
    }
}

private class Line(val path: Path, val brush: Brush, val width: Float, val strength: Float)

/** The background of the whole window, kept as one finished layer. */
@Composable
fun Modifier.deckBackground(): Modifier {
    val unit = LocalUnit.current
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val draw = backdrop(size, unit * density)
        onDrawBehind { draw() }
    }
}

/** Where something lies in the window. */
data class DeckPlace(val at: DpOffset, val window: DpSize)

/**
 * The piece of the background that belongs to this [place]. It hides the map, which stays loaded underneath, and shows
 * no edge of its own, because it is the same picture.
 */
@Composable
fun Modifier.deckCover(place: DeckPlace): Modifier {
    val unit = LocalUnit.current
    return graphicsLayer(clip = true, compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val draw = windowBackdrop(place, unit)
        onDrawBehind { draw() }
    }
}

/** The map is a surface of its own behind the window and cannot be clipped, so its corners are painted over. */
@Composable
fun Modifier.deckCorners(place: DeckPlace, radius: Int = DeckRadius.PANEL): Modifier {
    val unit = LocalUnit.current
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val corners = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius * unit * density)))
        }
        val draw = windowBackdrop(place, unit)
        onDrawBehind { clipPath(corners) { draw() } }
    }.deckPanel(radius.u, filled = false)
}

private fun CacheDrawScope.windowBackdrop(place: DeckPlace, unit: Float): DrawScope.() -> Unit {
    val draw = backdrop(Size(place.window.width.toPx(), place.window.height.toPx()), unit * density)
    val x = -place.at.x.toPx()
    val y = -place.at.y.toPx()
    return { translate(x, y) { draw() } }
}
