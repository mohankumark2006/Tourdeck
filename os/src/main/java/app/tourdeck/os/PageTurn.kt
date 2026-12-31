package app.tourdeck.os

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import app.tourdeck.os.design.DeckMotion
import app.tourdeck.os.design.u

/**
 * From one page of the dashboard to the next: the old one fades out, then the new one fades in and comes a little from
 * the side it lies on. There is one page at a time and one movement at a time. Whoever taps on meanwhile changes where it
 * goes; nothing is lined up. The background and the map stay where they are, and the map takes its new size unseen.
 */
@Stable
internal class PageTurn(first: Destination) {
    /** The page that is drawn. It follows the picked one as soon as the old one is gone. */
    var shown by mutableStateOf(first)
        private set
    var moving by mutableStateOf(false)
        private set
    /** Only read while drawing: a step of the movement composes nothing again. */
    private val seen = Animatable(1f)
    /** 1: the page is there. 0: only the background. */
    val strength get() = seen.value
    /** 1: it comes from the right, -1: from the left. */
    var side = 0
        private set

    suspend fun to(page: Destination) {
        if (page == shown && seen.value == 1f) {
            moving = false
            return
        }
        moving = true
        if (page != shown) {
            seen.animateTo(0f, DeckMotion.leave())
            side = if (page.order > shown.order) 1 else -1
            shown = page
            // The map draws its new size a moment later. Until then Android shows the old picture of it, stretched.
            if (page.hasMap && !DeckMotion.reduced) repeat(MAP_FRAMES) { withFrameNanos {} }
        }
        seen.animateTo(1f, DeckMotion.arrive())
        moving = false
    }

    /** For what is on the page. */
    @Composable
    fun page(clip: Boolean = false): Modifier {
        val way = DeckMotion.PAGE_WAY.u
        return Modifier.graphicsLayer {
            this.clip = clip
            alpha = seen.value
            // Coming only. The old one just fades.
            translationX = if (seen.isRunning && seen.targetValue == 1f) side * way.toPx() * (1 - seen.value) else 0f
        }
    }

    /** For the piece of background over the map while the map comes and goes. */
    fun veil(): Modifier = Modifier.graphicsLayer { alpha = 1 - seen.value }

    private companion object { const val MAP_FRAMES = 3 }

    private val Destination.order get() = railItem.ordinal * 2 + if (inRail) 0 else 1
}

@Composable
internal fun rememberPageTurn(current: Destination): PageTurn {
    val turn = remember { PageTurn(current) }
    LaunchedEffect(current) { turn.to(current) }
    return turn
}
