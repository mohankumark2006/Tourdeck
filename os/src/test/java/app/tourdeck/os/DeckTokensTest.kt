package app.tourdeck.os

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import app.tourdeck.os.design.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeckTokensTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun bothKindsOfScreenHaveTheSameColours() {
        mapOf(
            R.color.os_night to Deck.Night, R.color.os_foot to Deck.Foot, R.color.os_surface to Deck.Surface,
            R.color.os_surface_low to Deck.SurfaceLow, R.color.os_raised to Deck.Raised, R.color.os_cyan to Deck.Cyan,
            R.color.os_edge to Deck.Edge, R.color.os_text to Deck.Text, R.color.os_text_soft to Deck.TextSoft,
            R.color.os_off to Deck.Off, R.color.os_on_cyan to Deck.OnCyan, R.color.os_track to Deck.Track,
            R.color.os_good to Deck.Good, R.color.os_warning to Deck.Warning, R.color.os_error to Deck.Error,
            R.color.os_selected to Deck.Selected, R.color.os_pressed to Deck.Pressed
        ).forEach { (id, color) ->
            assertEquals(context.resources.getResourceEntryName(id), Integer.toHexString(color.toArgb()), Integer.toHexString(context.getColor(id)))
        }
    }

    @Test fun bothKindsOfScreenHaveTheSameTouchSizes() {
        val density = context.resources.displayMetrics.density
        assertEquals(DeckSize.TOUCH, context.resources.getDimension(R.dimen.os_touch) / density, 0.1f)
        assertEquals(DeckSize.TOUCH_PAGE, context.resources.getDimension(R.dimen.os_touch_page) / density, 0.1f)
        assertTrue(DeckSize.TOUCH >= 48f)
    }

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** 4.5 is what the accessibility rules ask of text, 3 of large text and icons. */
    @Test fun textCanBeReadOnEverySurface() {
        listOf(Deck.Night, Deck.Foot, Deck.Surface, Deck.SurfaceLow, Deck.Raised).forEach { under ->
            listOf(Deck.Text, Deck.TextSoft, Deck.Cyan, Deck.Warning, Deck.Error).forEach {
                assertTrue("$it on $under: ${contrast(it, under)}", contrast(it, under) >= 4.5f)
            }
        }
        assertTrue(contrast(Deck.OnCyan, Deck.Cyan) >= 4.5f)
        assertTrue(contrast(Deck.Text, Deck.Edge) >= 4.5f)
        assertTrue("large bold label", contrast(Deck.Text, Deck.Good) >= 3f)
    }

    @Test fun sizesGoUpInOrder() {
        val spaces = listOf(DeckSpace.XS, DeckSpace.S, DeckSpace.M, DeckSpace.L, DeckSpace.CARD, DeckSpace.XL, DeckSpace.PAGE)
        assertEquals(spaces.sorted().distinct(), spaces)
        val corners = listOf(DeckRadius.CONTROL, DeckRadius.ITEM, DeckRadius.PANEL, DeckRadius.RAIL, DeckRadius.BAR)
        assertEquals(corners.sorted().distinct(), corners)
        val text = listOf(DeckType.Small, DeckType.Label, DeckType.Body, DeckType.Title, DeckType.Heading, DeckType.Display).map { it.size }
        assertEquals(text.sorted().distinct(), text)
    }

    /** Colours and text sizes are written in the design folder and nowhere else. The boot film has its own artwork. */
    @Test fun screensWriteNoStylesOfTheirOwn() {
        val own = Regex("""Color\(0x|Color\.(White|Black|Gray|Red|Green|Blue|Yellow|Cyan)\b|"#[0-9A-Fa-f]{6,8}"|\d\.sp\b|fontSize|RoundedCornerShape\(""")
        val screens = File("src/main/java/app/tourdeck/os").listFiles { file -> file.extension == "kt" && !file.name.startsWith("Boot") }!!
        assertTrue("found the sources", screens.size > 8)
        val found = screens.flatMap { file -> file.readLines().filter(own::containsMatchIn).map { "${file.name}: ${it.trim()}" } }
        assertEquals(emptyList<String>(), found)
    }
}
