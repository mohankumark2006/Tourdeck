package app.tourdeck.os

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.Deck
import app.tourdeck.os.design.DeckArt
import app.tourdeck.os.design.deckPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.math.abs

/** The dial is drawn in fewer steps since batch 21. It has to look as before, and leave the rest of the dashboard alone. */
class DialTest : DrawTest() {
    /** The moving part as it was approved in batch 3, one tick after the other. */
    private fun DrawScope.approved(share: Float) {
        val r = size.minDimension / 2
        val c = center
        if (share > 0.002f) {
            val cyan = Brush.radialGradient(
                0.78f to DeckArt.DialInner, 0.9f to Deck.Cyan, 1f to DeckArt.DialOuter, center = c, radius = r * 0.93f
            )
            dialArc(c, r, SWEEP * share, cyan, 0.2f, 0.12f)
            dialArc(c, r, SWEEP * share, cyan)
        }
        for (i in 0..MAJOR * MINOR) {
            val major = i % MINOR == 0
            val reached = i <= share * MAJOR * MINOR
            rotate(START + SWEEP * i / (MAJOR * MINOR), c) {
                fun line(color: androidx.compose.ui.graphics.Color, from: Float, to: Float, width: Float, alpha: Float = 1f) =
                    drawLine(color, Offset(c.x + r * from, c.y), Offset(c.x + r * to, c.y), r * width, alpha = alpha)
                if (major) {
                    line(if (reached) Deck.Text else DeckArt.TickRest, 0.8f, 0.925f, 0.013f)
                    line(Deck.Cyan, 0.705f, 0.775f, 0.011f, 0.75f)
                } else line(if (reached) DeckArt.NotchReached else DeckArt.NotchRest, 0.8f, 0.925f, 0.008f)
            }
        }
    }

    private fun hand(name: String, draw: DrawScope.() -> Unit) =
        draw(name, 520, 520) { Spacer(Modifier.fillMaxSize().background(Deck.Night).drawBehind(draw)) }

    /** The largest step between two pictures in one colour of one point, and how many points differ visibly. */
    private fun apart(a: Bitmap, b: Bitmap): Pair<Int, Int> {
        var most = 0
        var many = 0
        for (y in 0 until a.height) for (x in 0 until a.width) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            val step = listOf(16, 8, 0).maxOf { abs((p shr it and 255) - (q shr it and 255)) }
            most = maxOf(most, step)
            if (step > 24) many++
        }
        return most to many
    }

    @Test fun looksAsItWasApproved() = listOf(0f, 0.001f, 0.03125f, 0.2f, 0.25f, 0.33f, 0.5f, 0.77f, 0.96875f, 1f).forEach { share ->
        val (most, many) = apart(hand("dial-before", { approved(share) }), hand("dial-now", { Hand(size).draw(this, share) }))
        assertTrue("at $share: $many points differ, by at most $most of 255", many <= 20)
    }

    /** Something new on one panel is no reason to record another one again. */
    @Config(sdk = [35])
    @Test fun aPanelIsLeftAloneWhenItsNeighbourChanges() {
        var speed by mutableStateOf(0f)
        var left = 0
        var right = 0
        val screen = show("panels", 400, 200) {
            Row {
                Box(Modifier.weight(1f).fillMaxHeight().deckPanel()) {
                    Spacer(Modifier.fillMaxSize().padding(9.dp).drawBehind { left++; drawCircle(Deck.Cyan, speed) })
                }
                Box(Modifier.weight(1f).fillMaxHeight().deckPanel()) {
                    Spacer(Modifier.fillMaxSize().padding(9.dp).drawBehind { right++; drawCircle(Deck.Cyan, 5f) })
                }
            }
        }
        val before = left to right
        repeat(5) { speed += 3f; screen.settle(); screen.record() }
        assertTrue("the changed one: ${left - before.first}", left - before.first >= 5)
        assertEquals("its neighbour", 0, right - before.second)
    }
}
