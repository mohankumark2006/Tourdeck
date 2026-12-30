package app.tourdeck.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckLayoutTest {
    /** Free width and height in dp: small and old phones, long phones, a foldable, tablets, and half a tablet. */
    private val screens = listOf(
        568f to 320f, 640f to 360f, 731f to 411f, 800f to 360f, 868f to 412f, 960f to 400f,
        841f to 701f, 960f to 600f, 1024f to 768f, 1280f to 800f, 600f to 900f, 800f to 1280f
    )

    @Test fun nothingOverlapsOrLeavesTheScreen() = screens.forEach { (width, height) ->
        val it = DeckLayout.of(width, height)
        val all = listOf(it.header, it.rail, it.map, it.gauge, it.music, it.weather, it.ride)
        for (a in all) assertTrue(
            "$width x $height: $a", a.x >= 0 && a.y >= 0 && a.right <= width + 0.1f && a.bottom <= height + 0.1f &&
                a.width > 0 && a.height > 0
        )
        for (i in all.indices) for (j in i + 1 until all.size) {
            val a = all[i]
            val b = all[j]
            val apart = a.right <= b.x + 0.1f || b.right <= a.x + 0.1f || a.bottom <= b.y + 0.1f || b.bottom <= a.y + 0.1f
            assertTrue("$width x $height: $a and $b", apart)
        }
        assertEquals("round", it.gauge.width, it.gauge.height, 0.01f)
    }

    @Test fun landscapeKeepsTheOrderOfTheDesign() = screens.filter { it.first > it.second * 1.2f }.forEach { (w, h) ->
        val it = DeckLayout.of(w, h)
        assertTrue(it.rail.right < it.map.x && it.map.right < it.gauge.x && it.gauge.right < it.music.x)
        assertTrue(it.music.bottom < it.weather.y && it.weather.bottom < it.ride.y)
        assertEquals(it.map.bottom, it.ride.bottom, 0.1f)
        // Five buttons a glove can hit, down to the smallest phones.
        assertTrue("$w x $h rail", it.rail.height / 5 >= 44f)
        assertTrue("$w x $h gauge", it.gauge.width >= h * 0.5f || it.gauge.width >= w * 0.25f)
    }

    /** Any mix of cards. The speed, the map and the odometer are always there and never smaller than usual. */
    @Test fun hiddenCardsLeaveNoHoleAndNothingImportantShrinks() = screens.forEach { (width, height) ->
        val usual = DeckLayout.of(width, height)
        for ((music, weather) in listOf(false to true, true to false, false to false)) {
            val it = DeckLayout.of(width, height, music, weather)
            val name = "$width x $height $music $weather"
            val shown = listOfNotNull(it.header, it.rail, it.map, it.gauge, it.ride, it.music.takeIf { music }, it.weather.takeIf { weather })
            for (a in shown) assertTrue("$name $a", a.x >= 0 && a.y >= 0 && a.right <= width + 0.1f && a.bottom <= height + 0.1f)
            for (i in shown.indices) for (j in i + 1 until shown.size) {
                val a = shown[i]
                val b = shown[j]
                assertTrue("$name: $a and $b", a.right <= b.x + 0.1f || b.right <= a.x + 0.1f || a.bottom <= b.y + 0.1f || b.bottom <= a.y + 0.1f)
            }
            assertEquals(name, usual.gauge.width, it.gauge.width, 0.01f)
            assertTrue(name, it.map.width >= usual.map.width - 0.1f && it.map.height >= usual.map.height - 0.1f)
            assertEquals("a call always rings in the same place", usual.call, it.call)
            assertEquals(usual.music.y, usual.call.y, 0.01f)
            assertEquals(usual.weather.bottom, usual.call.bottom, 0.1f)
            if (music != weather) assertEquals(name, usual.call, if (music) it.music else it.weather)
        }
    }
}
