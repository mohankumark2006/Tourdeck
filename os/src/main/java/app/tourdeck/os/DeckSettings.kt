package app.tourdeck.os

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One choice of the rider: its name in the storage, what it is before anybody chose, and how to read it. [value] is the
 * only copy in the app. Screens that read it are drawn again when it changes, so nothing has to ask for news.
 */
class Setting<T : Any> internal constructor(
    internal val key: String, val default: T, internal val file: String,
    /** Null for a value that is not one of the allowed ones. */
    private val read: (SharedPreferences, String) -> T?,
    private val write: (SharedPreferences.Editor, String, T) -> Unit,
    private val fit: (T) -> T = { it }
) {
    var value by mutableStateOf(default)
        private set

    /** Seen by every screen at once, and saved at once. A finger on a slider is [done] when it lets go. */
    fun choose(context: Context, to: T, done: Boolean = true) {
        val fits = fit(to)
        value = fits
        if (!done) return
        val prefs = prefs(context) ?: return
        prefs.edit().also { write(it, key, fits) }.apply()
    }

    internal fun load(context: Context) {
        val prefs = prefs(context) ?: return
        value = try {
            if (prefs.contains(key)) read(prefs, key) ?: default else default
        } catch (_: ClassCastException) {
            // Another kind of value under this name. The next choice replaces it.
            default
        }
    }

    /** Takes only this one out of its file: other things live there too. */
    internal fun reset(context: Context) {
        value = default
        prefs(context)?.edit()?.remove(key)?.apply()
    }

    /** Null while the phone has not been unlocked since it was switched on. Then the defaults hold. */
    private fun prefs(context: Context) = try {
        context.getSharedPreferences(file, Context.MODE_PRIVATE)
    } catch (_: IllegalStateException) {
        null
    }
}

/** When the screen of the dashboard stays on. */
enum class KeepAwake { Always, Navigating, Phone }

/** Which way round the phone hangs. All of them are landscape. */
enum class ScreenSide { Both, TopLeft, TopRight }

/** The phone's own text size counts as well; the larger of the two wins. */
enum class TextSize(val scale: Float) { Phone(1f), Large(1.15f), Largest(1.3f) }

enum class MapUp { Heading, North }

/** What happens to the music while a direction is spoken. */
enum class VoiceOverMusic { Lower, Pause }

/** How often the weather is asked for at most. Shorter than this the service does not want; longer would be old news. */
enum class WeatherEvery(val minutes: Int) { HalfHour(30), Hour(60) }

/**
 * Every setting of TOUR DECK OS, with its default. There is no other list and no second copy.
 *
 * What Android Auto itself is told stays with the receiver, see [ReceiverChoice]. The trip, the odometer, saved trips and
 * fuel are not settings and are kept elsewhere, so [reset] cannot reach them. Main thread only.
 */
object DeckSettings {
    private const val MAIN = "tourdeck"
    private const val NAVIGATION = "navigation"
    /** Darker than this nobody finds the way back to the slider in the sun. */
    val BRIGHTNESS = 20..100
    val VOICE_VOLUME = 20..100

    private val list = mutableListOf<Setting<*>>()
    val all: List<Setting<*>> get() = list

    // Display
    /** Off: Android's brightness, automatic or not, counts. */
    val ownBrightness = yesNo("ownBrightness", false)
    val brightness = percent("brightness", 80, BRIGHTNESS)
    val keepAwake = oneOf("keepAwake", KeepAwake.Always)
    val screenSide = oneOf("screenSide", ScreenSide.Both)
    val textSize = oneOf("textSize", TextSize.Phone)
    val reduceMotion = yesNo("reduceMotion", false)

    // Dashboard
    val speedUnit = oneOf("speedUnit", SpeedUnit.Kmh)
    val musicCard = yesNo("musicCard", true)
    val weatherCard = yesNo("weatherCard", true)
    /** Only the card without a route. Guidance is always shown. */
    val searchCard = yesNo("searchCard", true)

    // Navigation
    val distanceUnit = oneOf("distanceUnit", DistanceUnit.Kilometres)
    val muted = yesNo("muted", false, NAVIGATION)
    val voiceVolume = percent("voiceVolume", 100, VOICE_VOLUME, NAVIGATION)
    /** Empty until somebody chose: then it is the first one that is offered. */
    internal val profile = add(Setting("profile", "", NAVIGATION, { from, key ->
        from.getString(key, null)?.takeIf { name -> TravelProfile.entries.any { it.name == name } }
    }, { to, key, name -> to.putString(key, name) }))
    val reroute = yesNo("reroute", true, NAVIGATION)
    val mapUp = oneOf("mapUp", MapUp.Heading, NAVIGATION)

    // Audio and Bluetooth
    val voiceOverMusic = oneOf("voiceOverMusic", VoiceOverMusic.Lower)
    val albumPicture = yesNo("albumPicture", true)
    val deviceNames = yesNo("deviceNames", true)

    // Weather
    val temperatureUnit = oneOf("temperatureUnit", TemperatureUnit.Celsius)
    val weatherEvery = oneOf("weatherEvery", WeatherEvery.HalfHour)

    // Self Auto
    /** For a session on this phone that breaks off while it is on the screen. */
    val reconnect = yesNo("reconnect", true)

    fun load(context: Context) = list.forEach { it.load(context) }

    fun reset(context: Context) = list.forEach { it.reset(context) }

    private fun <T : Any> add(setting: Setting<T>) = setting.also { list += it }

    private fun yesNo(key: String, default: Boolean, file: String = MAIN) = add(
        Setting(key, default, file, { from, name -> from.getBoolean(name, default) }, { to, name, on -> to.putBoolean(name, on) })
    )

    private fun percent(key: String, default: Int, allowed: IntRange, file: String = MAIN) = add(Setting(
        key, default, file, { from, name -> from.getInt(name, default).takeIf { it in allowed } },
        { to, name, much -> to.putInt(name, much) }, { it.coerceIn(allowed) }
    ))

    /** By name: a later version may have other values in another order. */
    private inline fun <reified E : Enum<E>> oneOf(key: String, default: E, file: String = MAIN) = add(Setting(
        key, default, file, { from, name -> from.getString(name, null).let { kept -> enumValues<E>().firstOrNull { it.name == kept } } },
        { to, name, one -> to.putString(name, one.name) }
    ))
}
