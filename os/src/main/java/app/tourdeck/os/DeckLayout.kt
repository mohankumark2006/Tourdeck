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
    val page: Area,
    /** Where a call rings, on every page: the column of music and weather. */
    val call: Area
) {

    companion object {
        private const val DESIGN_WIDTH = 1672f
        // Less than the picture's 941: most of its empty strip at the bottom goes to readable text instead.
        private const val DESIGN_HEIGHT = 850f
        private const val TALL_WIDTH = 1000f
        private const val HEADER = 118f
        private const val RIDE = 115f
        private const val MAX_BODY = 900f
        private const val MAP_SHARE = 0.47f
        /** Of the whole page, without the two cards. */
        private const val WIDE_MAP_SHARE = 0.4f
        /** The ride bar needs this for a long odometer beside its name, so on a narrow screen the map takes less. */
        private const val RIDE_ROOM = 1000f
        private const val MUSIC_SHARE = 0.677f

        /**
         * A card that the rider does not want leaves its room to the other one. Without both, the map takes some of it
         * and the gauge moves to the middle of the rest. [music] and [weather] then have no use.
         */
        fun of(width: Float, height: Float, showMusic: Boolean = true, showWeather: Boolean = true): DeckLayout {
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
                val column = rest * (1 - MAP_SHARE)
                val cards = Area(page.right - column, top, column, upper)
                val none = !showMusic && !showWeather
                val mapWidth = if (none) min(page.width * WIDE_MAP_SHARE, page.width - gap - RIDE_ROOM * unit) else rest * MAP_SHARE
                val map = Area(left, top, mapWidth, body)
                val begin = map.right + gap
                val aside = if (none) (page.right - begin - dial) / 2 else 0f
                val gauge = Area(begin + aside, top + (upper - dial) / 2, dial, dial)
                val ride = Area(begin, top + upper + gap, page.right - begin, rideHeight)
                DeckLayout(unit, header, rail, map, gauge, music(cards, gap, showWeather), weather(cards, gap, showMusic), ride, page, cards)
            } else {
                // A window taller than wide, such as half of a tablet: the map on top, the rest below it.
                val dial = min(page.width * 0.46f, body * 0.38f)
                val ride = Area(left, top + body - rideHeight, page.width, rideHeight)
                val low = ride.y - gap - dial
                val cards = Area(left + dial + gap, low, page.right - left - dial - gap, dial)
                val gauge = Area(if (showMusic || showWeather) left else left + (page.width - dial) / 2, low, dial, dial)
                val map = Area(left, top, page.width, low - gap - top)
                DeckLayout(unit, header, rail, map, gauge, music(cards, gap, showWeather), weather(cards, gap, showMusic), ride, page, cards)
            }
        }

        private fun music(all: Area, gap: Float, shared: Boolean) =
            if (shared) all.copy(height = (all.height - gap) * MUSIC_SHARE) else all

        private fun weather(all: Area, gap: Float, shared: Boolean): Area {
            if (!shared) return all
            val height = (all.height - gap) * (1 - MUSIC_SHARE)
            return all.copy(y = all.bottom - height, height = height)
        }
    }
}
