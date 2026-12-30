package app.tourdeck.os

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.DeckSize
import app.tourdeck.os.design.DeckSpace
import kotlin.math.min

/** A place on the screen, in dp. */
data class Area(val x: Float, val y: Float, val width: Float, val height: Float) {
    val right get() = x + width
    val bottom get() = y + height
}

fun Modifier.at(area: Area) = offset(area.x.dp, area.y.dp).size(area.width.dp, area.height.dp)

/**
 * Where everything goes. The design is 1672 × 941; [unit] is the size of one of its pixels in dp. Panels keep their
 * order and proportions, the gauge stays round, and width that the design does not have goes to the map and the cards.
 */
class DeckLayout private constructor(
    val unit: Float,
    val header: Area,
    val rail: Area,
    val map: Area,
    val gauge: Area,
    val music: Area,
    val weather: Area,
    val ride: Area,
    /** Everything beside the rail: the big map, music, apps and phone. */
    val page: Area
) {
    /** Where a call rings, on every page: the column of music and weather. */
    val call get() = music.copy(height = weather.bottom - music.y)

    companion object {
        private const val DESIGN_WIDTH = 1672f
        // Less than the picture's 941: most of its empty strip at the bottom goes to readable text instead.
        private const val DESIGN_HEIGHT = 850f
        private const val TALL_WIDTH = 1000f
        private const val HEADER = 118f
        private const val RIDE = 115f
        private const val MAX_BODY = 900f
        private const val MAP_SHARE = 0.47f
        private const val MUSIC_SHARE = 0.677f

        fun of(width: Float, height: Float): DeckLayout {
            val wide = width >= height * 1.2f
            val unit = if (wide) min(height / DESIGN_HEIGHT, width / DESIGN_WIDTH)
                else min(height / DESIGN_WIDTH, width / TALL_WIDTH)
            val margin = DeckSpace.MARGIN * unit
            val gap = DeckSpace.M * unit
            val header = Area(0f, 0f, width, HEADER * unit)
            val top = header.bottom + gap
            val room = height - top - margin
            val body = if (wide) min(room, MAX_BODY * unit) else room
            val rail = Area(margin, top, maxOf(HEADER * unit, DeckSize.TOUCH + 8), body)
            val left = rail.right + gap
            val page = Area(left, top, width - margin - left, body)
            val rideHeight = maxOf(RIDE * unit, 44f)
            return if (wide) {
                val upper = body - rideHeight - gap
                val dial = min(upper, page.width * 0.34f)
                val rest = page.width - dial - 2 * gap
                val map = Area(left, top, rest * MAP_SHARE, body)
                val gauge = Area(map.right + gap, top + (upper - dial) / 2, dial, dial)
                val cards = Area(gauge.right + gap, top, page.right - gauge.right - gap, upper)
                val ride = Area(gauge.x, top + upper + gap, page.right - gauge.x, rideHeight)
                DeckLayout(unit, header, rail, map, gauge, music(cards, gap), weather(cards, gap), ride, page)
            } else {
                // A window taller than wide, such as half of a tablet: the map on top, the rest below it.
                val dial = min(page.width * 0.46f, body * 0.38f)
                val ride = Area(left, top + body - rideHeight, page.width, rideHeight)
                val low = ride.y - gap - dial
                val gauge = Area(left, low, dial, dial)
                val cards = Area(gauge.right + gap, low, page.right - gauge.right - gap, dial)
                val map = Area(left, top, page.width, low - gap - top)
                DeckLayout(unit, header, rail, map, gauge, music(cards, gap), weather(cards, gap), ride, page)
            }
        }

        private fun music(all: Area, gap: Float) = all.copy(height = (all.height - gap) * MUSIC_SHARE)

        private fun weather(all: Area, gap: Float): Area {
            val height = (all.height - gap) * (1 - MUSIC_SHARE)
            return all.copy(y = all.bottom - height, height = height)
        }
    }
}
