package app.tourdeck

import android.app.Application
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** The licences of the code inside the app ask for their notices to come with it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 35], qualifiers = "w800dp-h360dp-land-xhdpi")
class LicenceTest {
    private val about = Robolectric.buildActivity(AboutActivity::class.java).setup().get()

    private fun top() = org.robolectric.shadows.ShadowDialog.getLatestDialog() as AlertDialog

    @Test fun aboutNamesEveryoneWhoseCodeIsInside() {
        val text = about.findViewById<TextView>(R.id.td_about_text).text.toString()
        listOf("Michael A. Reid", "Andre Rinas", "LIVI", "xcertplay", "DiPlay", "CarLink", "FFmpeg", "libusb", "MapLibre", "Bouncy Castle",
            "OpenStreetMap contributors", "OpenFreeMap", "Photon", "OSRM", "MET Norway", "GNU AFFERO GENERAL PUBLIC LICENSE")
            .forEach { assertTrue(it, it in text) }
    }

    @Test fun everyLicenceTextOpens() {
        val files = about.assets.list("licences")!!.toList()
        assertEquals(listOf("Apache-2.0.txt", "GPL-3.0.txt", "Google-Play-services.txt", "LGPL-2.1.txt", "MIT-BSD-and-others.txt", "MapLibre.txt"), files.sorted())
        files.indices.forEach { i ->
            about.findViewById<View>(R.id.td_licence_texts).performClick()
            ShadowLooper.idleMainLooper()
            val names = top().listView
            assertEquals(files.size, names.count)
            shadowOf(names).performItemClick(i)
            ShadowLooper.idleMainLooper()
            assertTrue(files[i], top().listView.count > 20)
            top().dismiss()
        }
    }

    /** The account was renamed. Anyone could take the old name and offer "updates" there. */
    @Test fun nothingPointsToTheOldAccount() {
        val old = "mohankumark" + "2007"
        listOf("src/main", "src/github", "src/playstore", "../os/src/main", "../NOTICE.txt", "../PRIVACY.md").map(::File)
            .flatMap { it.walkTopDown().filter { f -> f.isFile && f.extension in setOf("kt", "java", "xml", "txt", "md") } }
            .forEach { assertFalse(it.path, old in it.readText()) }
    }
}
