package app.tourdeck

import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.core.text.HtmlCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

class AboutActivity : TourScreen() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tourdeck_about)
        findViewById<View>(R.id.td_back).setOnClickListener { finish() }
        findViewById<View>(R.id.td_licence_texts).setOnClickListener { showTexts() }
        val site = getString(R.string.developer_site)
        val html = buildString {
            append("<b>").append(getString(R.string.td_about_what)).append("</b><br/>")
            append(getString(R.string.copyright, Calendar.getInstance().get(Calendar.YEAR)))
            append("<br/><a href=\"$site\">$site</a><br/><br/>")
            // The licence requires these notices to stay with the app.
            append("<b>").append(getString(R.string.about_licences)).append("</b><br/>")
            append(asset("NOTICE.txt")).append("<br/>")
            append(asset("LICENSE"))
        }
        findViewById<TextView>(R.id.td_about_text).apply {
            text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY)
            movementMethod = LinkMovementMethod.getInstance()
        }
    }

    /** Long texts: a list draws only the lines on screen. */
    private fun showTexts() {
        val files = assets.list("licences").orEmpty()
        val names = files.map { it.removeSuffix(".txt").replace('-', ' ') }.toTypedArray()
        MaterialAlertDialogBuilder(this, R.style.DeckDialog).setTitle(R.string.td_licence_texts)
            .setItems(names) { _, i ->
                val lines = assets.open("licences/${files[i]}").bufferedReader().use { it.readLines() }
                MaterialAlertDialogBuilder(this, R.style.DeckDialog).setTitle(names[i])
                    .setAdapter(ArrayAdapter(this, R.layout.tourdeck_licence_line, lines), null)
                    .setPositiveButton(R.string.td_back, null).show()
            }.setPositiveButton(R.string.td_back, null).show()
    }

    private fun asset(name: String) =
        assets.open(name).bufferedReader().use { it.readText() }.replace("<", "&lt;").replace("\n", "<br/>")
}
