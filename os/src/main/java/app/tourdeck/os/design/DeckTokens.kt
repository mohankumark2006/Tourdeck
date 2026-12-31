package app.tourdeck.os.design

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tourdeck.os.DeckSettings

// Every colour, size, corner and glow of TOUR DECK. Screens take them from here and never write their own.
// res/values/os_tokens.xml has the same values for the screens made of Android views; DeckTokensTest compares the two.

/** The colours. */
object Deck {
    // Backgrounds, from far to near.
    /** Behind everything. */
    val Night = Color(0xFF010508)
    /** The second background: the lower edge of the screen. */
    val Foot = Color(0xFF04202B)
    /** Panels, from their upper edge to their lower one. */
    val Surface = Color(0xFF07131A)
    val SurfaceLow = Color(0xFF03090D)
    /** On a panel: buttons, fields, empty artwork. */
    val Raised = Color(0xFF10222B)

    // Accents.
    /** The first cyan: selection, progress, the one main action. */
    val Cyan = Color(0xFF00E5FF)
    /** The second, quiet cyan: outlines. Dark enough to carry white text. */
    val Edge = Color(0xFF2B7C93)

    // Text and icons.
    val Text = Color.White
    val TextSoft = Color(0xFFA9BCC6)
    /** Disabled or unknown. Never the only sign of it. */
    val Off = Color(0xFF4A5B64)
    /** On cyan. */
    val OnCyan = Color.Black

    /** Dividers, and the part of a line that is not reached yet. */
    val Track = Color(0xFF33464F)

    // States.
    val Good = Color(0xFF1E8E4E)
    /** The button that refuses or ends a call. Dark enough for white text. */
    val Refuse = Color(0xFFC62828)
    val Warning = Color(0xFFFFB300)
    val Error = Color(0xFFFF5252)
    val Selected = Cyan.copy(alpha = 0.14f)
    val Pressed = Cyan.copy(alpha = 0.22f)
    /** Over the screen, behind a dialog. */
    val Scrim = Color(0xCC010508)
}

/** Colours that only pictures use: the waves, the gauge, the sky and the map. */
internal object DeckArt {
    val HeaderTop = Color(0xFF03131B)
    val HeaderLow = Color(0xFF020B10)
    val Sheen = Color(0xFF00B8D9)

    val DialMiddle = Color(0xFF02080C)
    val DialBody = Color(0xFF02070B)
    val DialRim = Color(0xFF04141C)
    val DialRest = listOf(Color(0xFF0A3240), Color(0xFF0B5A7C), Color(0xFF0C7FB0))
    val DialInner = Color(0xFF00C2E8)
    val DialOuter = Color(0xFF7CF6FF)
    val TickRest = Color(0xFF9CC7D6)
    val NotchReached = Color(0x55003A4A)
    val NotchRest = Color(0x66021018)
    val RockTop = Color(0xFF17485A)
    val RockLow = Color(0xFF061C26)

    val SunTop = Color(0xFFFFD640)
    val SunLow = Color(0xFFFF9D00)
    val Ray = Color(0xFFFFC400)
    val Cloud = Color(0xFFB9C6CE)
    val CloudDark = Color(0xFF5C6B74)
    val CloudEmpty = Color(0xFF1B2A32)

    val Rider = Color(0xFF1597F5)

    // The map library wants text.
    const val LAND = "#03090D"
    const val GROUND = "#040C11"
    const val WATER = "#06222E"
    const val BUILDING = "#0A1A22"
    const val PARK = "#051418"
    const val ROAD_EDGE = "#081218"
    const val MOTORWAY = "#466B7B"
    const val MAIN_ROAD = "#33525F"
    const val STREET = "#1E343F"
    const val PATH = "#14262F"
    const val BORDER = "#24485A"
    const val PLACE = "#9DB6C2"
    const val ROUTE = "#00E5FF"
    const val ROUTE_GLOW = "#00B8E6"
    /** What of the route lies behind the rider. */
    const val ROUTE_DONE = "#1C5563"
    const val OTHER_ROUTE = "#6F97A8"
    const val RIDER = "#1597F5"
    const val RIDER_OLD = "#6B7F8A"
    const val MARK = "#FFFFFF"
}

/** Size of one pixel of the 1672 × 941 design, in dp. Text, spaces and corners grow and shrink with it. */
val LocalUnit = staticCompositionLocalOf { 0.485f }

val Int.u: Dp @Composable @ReadOnlyComposable get() = (this * LocalUnit.current).dp

/** One kind of text. [size] is in design pixels. */
class DeckStyle(
    val size: Int, val weight: FontWeight = FontWeight.Medium, val color: Color = Deck.Text, val italic: Boolean = false,
    /** Every digit as wide as the next, for numbers that change while you look. */
    val tabular: Boolean = false
)

/** The kinds of text. The speed itself is drawn, see [SpeedDigits]. */
object DeckType {
    /** The one big thing of a page or card: its title, the temperature. */
    val Display = DeckStyle(52, FontWeight.SemiBold, tabular = true)
    /** The next turn, the name of a tile, the title of a dialog. */
    val Heading = DeckStyle(40, FontWeight.SemiBold)
    /** Distances, the clock. */
    val Number = DeckStyle(40, FontWeight.SemiBold, tabular = true)
    /** The unit under the speed. */
    val Unit = DeckStyle(38, italic = true)
    /** The title inside a card or row. */
    val Title = DeckStyle(34, FontWeight.SemiBold)
    val Button = DeckStyle(34, FontWeight.Bold)
    val Body = DeckStyle(28, tabular = true)
    /** The second line, and names of values. */
    val Label = DeckStyle(26, color = Deck.TextSoft)
    /** Times under a line, small notes. */
    val Small = DeckStyle(23, tabular = true)

    /** Nothing is smaller than this many dp, on any screen. */
    const val SMALLEST = 11.5f
    /** The phone's own text size counts up to here on the dashboard, where every panel has a fixed place… */
    const val MOST_ON_DASHBOARD = 1.15f
    /** …and up to here on pages, which have room or scroll. */
    const val MOST_ON_PAGES = 1.3f
}

/** The gaps, in design pixels. Written as `DeckSpace.M.u`. */
object DeckSpace {
    const val XS = 8
    const val S = 12
    /** Between panels. */
    const val M = 16
    /** Edge of the screen. */
    const val MARGIN = 18
    const val L = 20
    /** Inside a card. */
    const val CARD = 26
    const val XL = 40
    /** Inside a page. */
    const val PAGE = 60
}

/** The corners, in design pixels. */
object DeckRadius {
    const val CONTROL = 26
    const val ITEM = 30
    const val PANEL = 38
    const val RAIL = 50
    const val BAR = 56
}

/** Heights, lines and icons that do not shrink on a small screen, in dp; icons are in design pixels. */
object DeckSize {
    /** Below this a gloved finger misses. */
    const val TOUCH = 48f
    /** The main control of a page. */
    const val TOUCH_PAGE = 56f
    val Line = 1.dp
    val LineStrong = 2.dp
    /** The ring around the control that a keyboard or remote has chosen. */
    val LineFocus = 3.dp
    const val ICON_SMALL = 34
    const val ICON = 50
    const val ICON_LARGE = 76
    const val ICON_TILE = 96
}

/** How strong the light is. */
internal object DeckGlow {
    const val PANEL = 0.10f
    const val PANEL_LINE = 0.15f
    const val HALO = 0.15f
    /** Width and strength of the layers of one line of light, from wide and faint to thin and bright. */
    val Line = listOf(14f to 0.05f, 8f to 0.08f, 4f to 0.18f, 1f to 1f)
}

/** Short, and only to show what changed. It stands still when animations are off in Android's settings or in ours. */
internal object DeckMotion {
    const val QUICK = 180
    val reduced get() = DeckSettings.reduceMotion.value
    fun <T> quick(): AnimationSpec<T> = if (reduced) snap() else tween(QUICK)
    /** From page to page. The same times are in res/anim for the screens of the app around the dashboard. */
    const val PAGE_WAY = 28
    fun leave(): AnimationSpec<Float> = if (reduced) snap() else tween(90, easing = FastOutLinearInEasing)
    fun arrive(): AnimationSpec<Float> = if (reduced) snap() else tween(220, easing = LinearOutSlowInEasing)
    /** Half a second, never past its goal, and without a stop when the next goal comes on the way. */
    fun gauge(): AnimationSpec<Float> =
        if (reduced) snap() else spring(Spring.DampingRatioNoBouncy, 90f, visibilityThreshold = 0.2f)
}

@Composable
@ReadOnlyComposable
fun deckShape(radius: Int) = RoundedCornerShape(radius.u)
