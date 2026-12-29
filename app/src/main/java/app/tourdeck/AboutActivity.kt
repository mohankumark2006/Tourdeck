package app.tourdeck

import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.View
import android.widget.TextView
import androidx.core.text.HtmlCompat
import java.util.Calendar

class AboutActivity : TourScreen() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tourdeck_about)
        findViewById<View>(R.id.td_back).setOnClickListener { finish() }
        val site = getString(R.string.developer_site)
        val html = buildString {
            append("<b>").append(getString(R.string.td_about_what)).append("</b><br/>")
            append(getString(R.string.copyright, Calendar.getInstance().get(Calendar.YEAR)))
            append("<br/><a href=\"$site\">$site</a><br/><br/>")
            // The licence requires these notices to stay with the app.
            append("<b>").append(getString(R.string.about_licences)).append("</b><br/>")
            append(asset("NOTICE.txt")).append("<br/>")
            append(getString(R.string.about_carplay_credit)).append("<br/><br/>")
            append(asset("LICENSE"))
        }
        findViewById<TextView>(R.id.td_about_text).apply {
            text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY)
            movementMethod = LinkMovementMethod.getInstance()
        }
    }

    private fun asset(name: String) =
        assets.open(name).bufferedReader().use { it.readText() }.replace("<", "&lt;").replace("\n", "<br/>")
}
