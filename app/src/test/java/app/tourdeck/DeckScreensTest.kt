package app.tourdeck

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import app.tourdeck.os.R as OsR

/** The screens made of Android views wear the dashboard's design. The pictures land in build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w800dp-h360dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeckScreensTest {
    private val context: Context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.TourdeckTheme)

    private val pages = mapOf(
        "home" to R.layout.tourdeck_home, "settings" to R.layout.tourdeck_settings, "trips" to R.layout.tourdeck_trips,
        "fuel" to R.layout.tourdeck_fuel, "about" to R.layout.tourdeck_about
    )

    private fun inflate(layout: Int): View = LayoutInflater.from(context).inflate(layout, null)

    private fun draw(name: String, view: View, width: Int = 1600, height: Int = 720): Bitmap {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val file = File("build/screens/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return picture
    }

    private fun all(view: View): List<View> =
        listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()

    private fun near(expected: Int, seen: Int) = listOf(16, 8, 0).all { kotlin.math.abs((expected shr it and 255) - (seen shr it and 255)) <= 3 }

    @Test fun everyPageStandsOnTheSameNight() {
        val night = context.getColor(OsR.color.os_night)
        pages.forEach { (name, layout) ->
            val picture = draw(name, inflate(layout))
            assertTrue("$name top", near(night, picture.getPixel(1, 1)))
            assertTrue("$name foot", near(context.getColor(OsR.color.os_foot), picture.getPixel(1, 719)))
        }
    }

    @Test fun buttonsAreBigEnoughAndKeepLongNames() {
        val long = "Paramètres de l'unité"
        pages.forEach { (name, layout) ->
            val view = inflate(layout)
            val buttons = all(view).filterIsInstance<TextView>().filter { it.minHeight >= 48 && it !is EditText }
            assertTrue(name, buttons.isNotEmpty())
            if (name == "home") {
                view.findViewById<View>(R.id.td_try_again).visibility = View.VISIBLE
                view.findViewById<TextView>(R.id.td_main_action).setText(R.string.td_server_action)
                buttons.filter { it.id != R.id.td_main_action }.forEach { it.text = long }
            }
            draw("$name-long", view)
            buttons.filter { it.isShown || it.visibility == View.VISIBLE }.forEach {
                assertTrue("$name ${it.text} is ${it.width} x ${it.height}", it.height >= 96 && it.width >= 96)
                val end = it.layout
                assertEquals("$name ${it.text}", 0, end.getEllipsisCount(end.lineCount - 1))
                val right = generateSequence(it as View) { child -> child.parent as? View }.sumOf { child -> child.left } + it.width
                assertTrue("$name ${it.text} ends at $right", right <= 1600)
                val words = (0 until end.lineCount - 1).map { line -> it.text[end.getLineEnd(line) - 1] }
                assertTrue("$name ${it.text} breaks inside a word", words.all { last -> last.isWhitespace() })
            }
        }
    }

    @Test fun theChosenOneLooksChosen() {
        val row = ViewGroup.LayoutParams(300, 120)
        fun picture(name: String, set: (View) -> Unit): Bitmap {
            val view = LayoutInflater.from(context).inflate(R.layout.tourdeck_choice, android.widget.LinearLayout(context), false)
            view.layoutParams = row
            (view as TextView).text = "Auto"
            set(view)
            return draw("choice-$name", view, 300, 120)
        }
        val plain = picture("plain") {}
        val chosen = picture("chosen") { it.isSelected = true }
        val edge = context.getColor(OsR.color.os_edge)
        assertTrue(near(edge, plain.getPixel(150, 0)))
        assertTrue(near(context.getColor(OsR.color.os_cyan), chosen.getPixel(150, 1)))
        // The frame is thicker too, for eyes that do not see the colour.
        assertNotEquals(plain.getPixel(150, 3), chosen.getPixel(150, 3))
    }

    /** Really opened: a style can name every colour right and still not open. */
    @Test fun everyKindOfDialogOpensInTheDeckColours() {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).also { it.get().setTheme(R.style.TourdeckTheme) }.setup().get()
        fun dialog(name: String, on: AppCompatActivity = activity, fill: MaterialAlertDialogBuilder.() -> Unit): AlertDialog {
            val dialog = MaterialAlertDialogBuilder(on, R.style.DeckDialog).apply(fill).show()
            shadowOf(Looper.getMainLooper()).idle()
            val picture = draw("dialog-$name", dialog.window!!.decorView, 1000, 700)
            assertTrue("$name is dark", near(context.getColor(OsR.color.os_surface), picture.getPixel(500, 620)))
            return dialog
        }
        // The exit menu and the ride panel open over Android Auto, which wears the receiver's theme.
        dialog("over-auto", Robolectric.buildActivity(AppCompatActivity::class.java).also { it.get().setTheme(R.style.AppTheme) }.setup().get()) {
            setTitle(R.string.td_new_trip_title).setMessage(R.string.td_new_trip_message).setPositiveButton(R.string.td_new_trip, null)
        }
        var answers = 0
        val question = dialog("question") {
            setTitle(R.string.td_new_trip_title).setMessage(R.string.td_new_trip_message)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.td_new_trip) { _, _ -> answers++ }
        }
        val yes = question.getButton(AlertDialog.BUTTON_POSITIVE)
        assertEquals(context.getColor(OsR.color.os_cyan), yes.backgroundTintList!!.defaultColor)
        assertEquals(context.getColor(OsR.color.os_on_cyan), yes.currentTextColor)
        assertEquals(context.getColor(OsR.color.os_text), question.getButton(AlertDialog.BUTTON_NEGATIVE).currentTextColor)
        assertTrue("${yes.height}", yes.height >= 96)
        yes.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, answers)
        dialog("choice") {
            setTitle(R.string.td_speed_alert_title).setNegativeButton(R.string.cancel, null)
                .setSingleChoiceItems(arrayOf("Off", "60 km/h", "80 km/h"), 1, null)
        }
        dialog("menu") {
            setTitle(R.string.exit_dialog_title)
                .setAdapter(android.widget.ArrayAdapter(getContext(), R.layout.dialog_exit_item, R.id.text, arrayOf("Stop", "Dashboard")), null)
        }
    }

    /** One place for colours: these layouts and styles name them and never write them. */
    @Test fun screensWriteNoColoursOfTheirOwn() {
        val files = File("src/main/res/layout").listFiles { file -> file.name.startsWith("tourdeck_") }!!.toList() +
            File("src/main/res/values/tourdeck.xml")
        assertTrue(files.size > 8)
        assertEquals(emptyList<String>(), files.filter { Regex("\"#[0-9A-Fa-f]{3,8}\"|>#[0-9A-Fa-f]{6,8}<").containsMatchIn(it.readText()) }.map { it.name })
        assertEquals("the old green", emptyList<String>(), File("src/main/res").walk().filter { it.extension == "xml" }
            .filter { Regex("#(CC)?16855F|#4CC79A", RegexOption.IGNORE_CASE).containsMatchIn(it.readText()) }.map { it.name }.toList())
    }
}
