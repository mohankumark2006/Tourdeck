package app.tourdeck

import android.content.Context
import app.tourdeck.os.ReceiverChoice
import app.tourdeck.utils.Settings

/** The few things Android Auto on this phone is told. The receiver's own [Settings] keep them; there is no copy. */
object SelfAutoChoices {
    fun of(context: Context): List<ReceiverChoice> {
        val settings = Settings(context)
        fun text(id: Int) = context.getString(id)
        return listOf(
            choice(text(R.string.td_set_size), 1,
                listOf(80 to text(R.string.td_set_small), 100 to text(R.string.td_set_normal), 130 to text(R.string.td_set_large)),
                { settings.textSizePercent }, { settings.textSizePercent = it }),
            choice(text(R.string.td_set_look), 0,
                listOf(Settings.NightMode.AUTO to text(R.string.td_set_auto), Settings.NightMode.DAY to text(R.string.td_set_day),
                    Settings.NightMode.NIGHT to text(R.string.td_set_night)),
                { settings.nightMode }, { settings.nightMode = it }),
            choice(text(R.string.td_set_quality), 0,
                listOf(Settings.Resolution.AUTO.id to text(R.string.td_set_auto), Settings.Resolution._1280x720.id to "720p",
                    Settings.Resolution._1920x1080.id to "1080p"),
                { settings.resolutionId }, { settings.resolutionId = it; forgetSlowLink(settings) }),
            choice(text(R.string.td_set_smooth), 1, listOf(30, 60).map { it to context.getString(R.string.td_set_fps, it) },
                { settings.fpsLimit }, { settings.fpsLimit = it; forgetSlowLink(settings) }),
            choice(text(R.string.td_set_driver), 0,
                listOf(false to text(R.string.td_set_left), true to text(R.string.td_set_right)),
                { settings.rightHandDrive }, { settings.rightHandDrive = it })
        )
    }

    private fun <T> choice(title: String, default: Int, options: List<Pair<T, String>>, read: () -> T, write: (T) -> Unit) =
        ReceiverChoice(title, options.map { it.second }, default, {
            try {
                options.indexOfFirst { it.first == read() }
            } catch (_: ClassCastException) {
                // Another kind of value under this name: none is marked, and the next tap replaces it.
                -1
            }
        }, { write(options[it].first) })

    /** After a link that was too slow the picture is held down. A new choice is the way back. */
    private fun forgetSlowLink(settings: Settings) {
        settings.videoProfileStarvationCapStored = false
        settings.videoProfileStarvationCapLinks = emptySet()
    }
}
