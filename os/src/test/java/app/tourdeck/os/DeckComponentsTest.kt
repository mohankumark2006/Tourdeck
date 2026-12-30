package app.tourdeck.os

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeckComponentsTest : DrawTest() {
    private val page = Modifier.fillMaxSize().background(Deck.Night).padding(16.dp)
    private val gap = Arrangement.spacedBy(12.dp)
    private val long = "Einstellungen für die Kopfeinheit von Android Auto"

    @Before fun host() = FakeMaps.host()

    @Test fun buttonsAnswerOnlyWhenTheyCan() {
        val taps = mutableListOf<String>()
        val shown = show("catalog-buttons", 1000, 420) {
            Column(page, gap) {
                Row(horizontalArrangement = gap) {
                    DeckButton("Primary", kind = DeckKind.Primary) { taps += "primary" }
                    DeckButton("Secondary") { taps += "secondary" }
                    DeckButton("Call", kind = DeckKind.Call, icon = R.drawable.os_ic_phone) { taps += "call" }
                    DeckButton("Off", enabled = false) { taps += "off" }
                    DeckButton("Working", loading = true) { taps += "working" }
                }
                Row(horizontalArrangement = gap) {
                    DeckIconButton(R.drawable.os_ic_next, "Next") { taps += "next" }
                    DeckIconButton(R.drawable.os_ic_play, "Play", kind = DeckIconKind.Ring) { taps += "play" }
                    DeckIconButton(R.drawable.os_ic_map, "Map", kind = DeckIconKind.Raised, color = Deck.Cyan) { taps += "map" }
                    DeckIconButton(R.drawable.os_ic_previous, "Previous", enabled = false) { taps += "previous" }
                }
            }
        }
        listOf("Primary", "Secondary", "Call", "Off", "Working", "Next", "Play", "Map", "Previous").forEach(shown::tap)
        assertEquals(listOf("primary", "secondary", "call", "next", "play", "map"), taps)
        assertNotNull(shown.node("Off").config.getOrNull(SemanticsProperties.Disabled))
        assertEquals("Loading", shown.node("Working").config.getOrNull(SemanticsProperties.StateDescription))
        shown.nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null }.forEach {
            assertTrue("${it.config} is ${it.size}", it.size.width >= 96 && it.size.height >= 96)
        }
    }

    @Test fun togglesSlidersAndRailSayTheirState() {
        var on by mutableStateOf(false)
        var level by mutableFloatStateOf(0.25f)
        var stuck = 0
        var screen by mutableStateOf(Destination.Home)
        val shown = show("catalog-controls", 1000, 760) {
            Row(page, gap) {
                Rail(screen, Modifier.width(80.dp).fillMaxHeight()) { screen = it }
                Column(Modifier.weight(1f), gap) {
                    DeckToggle("Switch", on) { on = it }
                    DeckToggle("Switch on", true) {}
                    DeckToggle("No switch", true, enabled = false) { stuck++ }
                    DeckSlider(level, "Level", said = "quarter") { level = it }
                    DeckSlider(0.6f, "Fixed", enabled = false) { stuck++ }
                    DeckSlider(null, "Unknown") { stuck++ }
                }
            }
        }
        assertEquals(ToggleableState.Off, shown.node("Switch").config[SemanticsProperties.ToggleableState])
        listOf("Switch", "No switch", "Level", "Fixed", "Unknown").forEach(shown::tap)
        assertTrue(on)
        assertEquals(0, stuck)
        assertEquals("the middle was tapped", 0.5f, level, 0.03f)
        assertEquals(ToggleableState.On, shown.node("Switch").config[SemanticsProperties.ToggleableState])
        assertEquals(0.5f, shown.node("Level").config[SemanticsProperties.ProgressBarRangeInfo].current, 0.03f)
        assertNull("nobody knows it", shown.node("Unknown").config.getOrNull<ProgressBarRangeInfo>(SemanticsProperties.ProgressBarRangeInfo))
        // A screen reader can move it too.
        shown.node("Level").config[SemanticsActions.SetProgress].action!!(0.9f)
        assertEquals(0.9f, level, 0.001f)

        Destination.entries.filter { it.inRail }.forEach { place ->
            shown.tap(place.label)
            assertEquals(place, screen)
            assertEquals(
                listOf(place.label),
                shown.nodes().filter { it.config.getOrNull(SemanticsProperties.Selected) == true }
                    .map { it.config[SemanticsProperties.ContentDescription].single() }
            )
        }
    }

    @Test fun fieldsTakeTextAndSayWhatIsWrong() {
        var text by mutableStateOf("")
        val shown = show("catalog-fields", 1000, 760) {
            Column(page, gap) {
                DeckSearchField(text, { text = it }, "Where to?") {}
                DeckTextField("12x", {}, "Litres", error = "Enter a number")
                DeckTextField("Not now", {}, "Locked", enabled = false)
            }
        }
        shown.node("Where to?").config[SemanticsActions.SetText].action!!(AnnotatedString("Mysuru"))
        assertEquals("Mysuru", text)
        shown.settle()
        shown.tap("Clear")
        assertEquals("", text)
        assertEquals("Enter a number", shown.node("Litres").config[SemanticsProperties.Error])
        shown.node("Enter a number")
        assertNotNull(shown.node("Locked").config.getOrNull(SemanticsProperties.Disabled))
    }

    @Test fun newLettersReplaceTheOldWords() {
        var text by mutableStateOf("Mysuru")
        val shown = show("field-again", 1000, 300) { Column(page, gap) { DeckSearchField(text, { text = it }, "Where to?") {} } }
        shown.node("Where to?").config[SemanticsActions.RequestFocus].action!!()
        shown.settle()
        shown.node("Where to?").config[SemanticsActions.InsertTextAtCursor].action!!(AnnotatedString("H"))
        shown.settle()
        shown.node("Where to?").config[SemanticsActions.InsertTextAtCursor].action!!(AnnotatedString("assan"))
        assertEquals("Hassan", text)
    }

    @Test fun dialogsNeedAClearAnswer() {
        val said = mutableListOf<String>()
        val shown = show("catalog-dialog", 1600, 720) {
            Box(Modifier.fillMaxSize().background(Deck.Night)) {
                DeckButton("Behind", Modifier.deckBehind(true)) { said += "behind" }
                DeckDialog(
                    "Start a new trip?", "This trip is saved in Trips. The numbers go back to zero.", "New trip", "Cancel",
                    onNo = { said += "no" }
                ) { said += "yes" }
            }
        }
        shown.tap("Start a new trip?")
        assertEquals("a tap on the dialog is no answer", emptyList<String>(), said)
        shown.tap("New trip")
        shown.tap("Cancel")
        shown.tap(5f, 5f)
        assertEquals(listOf("yes", "no", "no"), said)
        assertTrue("the screen behind is silent", shown.nodes().none { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Behind" } == true
        })
    }

    @Test fun sheetsScrollAndClose() {
        val said = mutableListOf<String>()
        val shown = show("catalog-sheet", 1600, 720) {
            Box(Modifier.fillMaxSize().background(Deck.Night)) {
                DeckSheet("Beep when I go over", onClose = { said += "closed" }) {
                    listOf("60 km/h", "80 km/h", "100 km/h", "120 km/h", "140 km/h", "160 km/h").forEach {
                        DeckListRow(it, "") { said += it }
                    }
                }
            }
        }
        shown.tap("60 km/h")
        shown.tap("Close")
        shown.tap(800f, 5f)
        assertEquals(listOf("60 km/h", "closed", "closed"), said)
        assertTrue(shown.nodes().any { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null })
    }

    @Test fun messagesDifferByMoreThanColour() {
        val icons = DeckTone.entries.map { it.color to it.icon }.distinct()
        assertEquals(DeckTone.entries.size, icons.size)
        assertFalse(DeckTone.Neutral.icon == DeckTone.Warning.icon || DeckTone.Good.icon == DeckTone.Warning.icon)
        var again = 0
        val shown = show("catalog-messages", 1600, 720) {
            Column(page, gap) {
                Row(Modifier.weight(1f), gap) {
                    DeckMessage("Loading contacts", Modifier.weight(1f), loading = true)
                    DeckMessage("Nothing found", Modifier.weight(1f), "Try another name, or add the town.", R.drawable.os_ic_search)
                    DeckMessage(
                        "Search needs an internet connection", Modifier.weight(1f), tone = DeckTone.Error, action = "Try again"
                    ) { again++ }
                }
                DeckSectionHeader("Badges")
                Row(horizontalArrangement = gap) { DeckTone.entries.forEach { DeckBadge(it.name, it) } }
                DeckInfoRow("Trip", "126.4 km", Modifier.width(260.dp), R.drawable.os_ic_route)
            }
        }
        shown.tap("Try again")
        assertEquals(1, again)
        assertTrue(shown.nodes().any { it.config.getOrNull(SemanticsProperties.Heading) != null })
    }

    @Test fun longLabelsWrap() {
        val shown = show("catalog-long", 900, 700) {
            Column(page, gap) {
                DeckButton(long, Modifier.width(220.dp)) {}
                DeckToggle(long, true, Modifier.width(260.dp)) {}
                DeckListRow(long, long, Modifier.width(260.dp)) {}
                DeckInfoRow(long, "12,450 km", Modifier.width(360.dp))
            }
        }
        shown.texts().forEach { (text, result) -> assertFalse("cut: $text", cut(result)) }
    }

    /** The name of every tile is whole on small screens too, with large text set on the phone. */
    @Test fun applicationNamesAreNeverCut() {
        listOf(568f to 320f, 640f to 360f, 800f to 480f, 915f to 412f, 1280f to 800f).forEach { (w, h) ->
            val layout = DeckLayout.of(w, h)
            val shown = show("apps-${w.toInt()}x${h.toInt()}", (layout.page.width * 2).toInt(), (layout.page.height * 2).toInt()) {
                TextSize(1.3f) {
                    DeckTheme(layout.unit) {
                        DeckTextScale(DeckType.MOST_ON_PAGES) { AppsScreen(Modifier.fillMaxSize().background(Deck.Night)) {} }
                    }
                }
            }
            shown.texts().filter { it.first in setOf("Self Auto", "Phone", "Trips", "Fuel", "New trip") }.also { assertEquals(5, it.size) }
                .forEach { (text, result) -> assertFalse("$text is cut at $w x $h", cut(result)) }
        }
    }

    /** The page hides the map with the background's own picture, so no square edge can show in its corners. */
    @Test fun applicationsPageHasNoCornersOfItsOwn() {
        val layout = DeckLayout.of(900f, 400f)
        val area = layout.page
        val place = DeckPlace(DpOffset(area.x.dp, area.y.dp), DpSize(900.dp, 400.dp))
        val bare = draw("corners-bare", 1800, 800) { DeckTheme(layout.unit) { Box(Modifier.fillMaxSize().deckBackground()) } }
        val apps = draw("corners-apps", 1800, 800) {
            DeckTheme(layout.unit) {
                Box(Modifier.fillMaxSize().deckBackground()) {
                    // The map, as bright as can be.
                    Box(Modifier.at(area).background(androidx.compose.ui.graphics.Color.White))
                    AppsScreen(Modifier.at(area).deckCover(place)) {}
                }
            }
        }
        val l = (area.x * 2).toInt() + 2
        val t = (area.y * 2).toInt() + 2
        val r = (area.right * 2).toInt() - 3
        val b = (area.bottom * 2).toInt() - 3
        listOf(l to t, r to t, l to b, r to b).forEach { (x, y) ->
            val one = bare.getPixel(x, y)
            val two = apps.getPixel(x, y)
            listOf(16, 8, 0).forEach { shift ->
                assertTrue("corner $x,$y: ${Integer.toHexString(one)} ${Integer.toHexString(two)}",
                    kotlin.math.abs((one shr shift and 255) - (two shr shift and 255)) <= 3)
            }
        }
    }

    @Test fun textFollowsThePhoneUpToALimit() {
        fun height(scale: Float) = show("scale-$scale", 600, 200) {
            TextSize(scale) { DeckTheme { Box { DeckText("Trip", DeckType.Title) } } }
        }.texts().single().second.size.height
        val normal = height(1f)
        assertTrue(height(1.15f) > normal)
        assertEquals("the dashboard has a limit", height(1.15f), height(2f))
    }

    /** By colour, by a tick and by a thicker frame, for eyes that do not see the colour. */
    @Test fun theChosenOneLooksChosen() {
        fun picture(name: String, chosen: Int) = draw("choice-$name", 600, 200) {
            Column(Modifier.fillMaxSize().background(Deck.Night)) { DeckChoices("Units", listOf("One", "Two"), chosen) {} }
        }
        val plain = picture("none", -1)
        val first = picture("first", 0)
        fun left(p: android.graphics.Bitmap, half: Int): Int {
            var n = 0
            for (y in 0 until p.height) for (x in half * 300 until half * 300 + 300) if (cyan(p.getPixel(x, y))) n++
            return n
        }
        assertEquals("nothing chosen", 0, left(plain, 0) + left(plain, 1))
        assertEquals("the other one stays plain", 0, left(first, 1))
        assertTrue("frame and tick", left(first, 0) > 1000)
    }
}
