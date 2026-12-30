package app.tourdeck.os

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.tourdeck.os.design.*
import kotlin.math.roundToInt

enum class SettingsPage(val label: String, val icon: Int) {
    Display("Display", R.drawable.os_ic_info),
    Dashboard("Dashboard", R.drawable.os_ic_home),
    Navigation("Navigation", R.drawable.os_ic_navigate),
    Audio("Audio & Bluetooth", R.drawable.os_ic_bluetooth),
    Weather("Weather", R.drawable.os_ic_cloud),
    SelfAuto("Self Auto", R.drawable.os_ic_car),
    General("General", R.drawable.os_ic_settings),
    About("About", R.drawable.os_ic_flag)
}

/** What the settings page needs from the app around it. */
class SettingsHost(
    val version: String,
    /** What Android Auto is told. */
    val receiver: List<ReceiverChoice>,
    val open: (Destination) -> Unit,
    val openAndroidAuto: () -> Unit,
    val close: () -> Unit
)

/** Puts the settings page on a screen of the app, which keeps its own rules for being open. */
fun showSettings(activity: ComponentActivity, host: SettingsHost) = activity.setContent {
    DeckDisplay.Follow(activity)
    DeckTheme { SettingsScreen(host) }
}

/** The kinds on the left, their choices on the right. Every choice counts and is kept at once. */
@Composable
internal fun SettingsScreen(host: SettingsHost, start: SettingsPage = SettingsPage.Display) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf(start) }
    var asking by rememberSaveable { mutableStateOf(false) }
    // Android's answer can change while its own settings lie over this page.
    var looks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        looks++
        onPauseOrDispose {}
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Deck.Night)) {
        val layout = DeckLayout.of(maxWidth.value, maxHeight.value)
        DeckTheme(layout.unit) { DeckTextScale(DeckType.MOST_ON_PAGES) {
            Spacer(Modifier.fillMaxSize().deckBackground())
            Row(
                Modifier.fillMaxSize().deckBehind(asking).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(DeckSpace.MARGIN.u), Arrangement.spacedBy(DeckSpace.M.u)
            ) {
                Column(Modifier.weight(0.3f).fillMaxHeight(), Arrangement.spacedBy(DeckSpace.S.u)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DeckSpace.M.u)) {
                        DeckButton("Back", onTap = host.close)
                        DeckText("Settings", DeckType.Heading, Modifier.semantics { heading() })
                    }
                    BoxWithConstraints(Modifier.weight(1f).deckPanel()) {
                        val row = kindHeight((maxHeight - DeckSpace.S.u).value)
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(DeckSpace.S.u).selectableGroup()) {
                            SettingsPage.entries.forEach { Kind(it, it == page, row) { page = it } }
                        }
                    }
                }
                key(page) {
                    Column(
                        Modifier.weight(0.7f).fillMaxHeight().deckPanel().verticalScroll(rememberScrollState())
                            .padding(DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.L.u)
                    ) {
                        when (page) {
                            SettingsPage.Display -> DisplayPage()
                            SettingsPage.Dashboard -> DashboardPage()
                            SettingsPage.Navigation -> NavigationPage()
                            SettingsPage.Audio -> AudioPage(host, looks)
                            SettingsPage.Weather -> WeatherPage(host, looks)
                            SettingsPage.SelfAuto -> SelfAutoPage(host)
                            SettingsPage.General -> GeneralPage(looks) { asking = true }
                            SettingsPage.About -> AboutPage(host)
                        }
                    }
                }
            }
            if (asking) DeckDialog(
                "Reset all settings?",
                "Every choice on these pages goes back to the start, also those for Android Auto. Your trips, odometer, fuel log, " +
                    "speed warning, connection type and permissions stay as they are.",
                "Reset", "Cancel", onNo = { asking = false }
            ) {
                DeckSettings.reset(context)
                host.receiver.forEach(ReceiverChoice::reset)
                asking = false
            }
        } }
    }
}

/** In dp. Where not all of them fit, the edge cuts one in half: that shows that there is more below. */
internal fun kindHeight(room: Float): Float {
    val all = SettingsPage.entries.size
    if (room >= all * DeckSize.TOUCH) return DeckSize.TOUCH
    val whole = (room / DeckSize.TOUCH - 0.5f).toInt().coerceAtLeast(1)
    return maxOf(room / (whole + 0.5f), DeckSize.TOUCH)
}

@Composable
private fun Kind(page: SettingsPage, chosen: Boolean, height: Float, onPick: () -> Unit) {
    val shape = deckShape(DeckRadius.CONTROL)
    Row(
        Modifier.fillMaxWidth().heightIn(min = height.dp)
            .then(if (chosen) Modifier.background(Deck.Selected, shape).border(DeckSize.LineStrong, Deck.Cyan, shape) else Modifier)
            .selectable(chosen, null, deckIndication(shape), role = Role.Tab, onClick = onPick)
            .padding(horizontal = DeckSpace.M.u, vertical = DeckSpace.XS.u),
        Arrangement.spacedBy(DeckSpace.M.u), Alignment.CenterVertically
    ) {
        Icon(painterResource(page.icon), null, Modifier.size(DeckSize.ICON_SMALL.u), if (chosen) Deck.Cyan else Deck.TextSoft)
        DeckText(page.label, DeckType.Body, lines = 2)
    }
}

// ---- The rows ----

@Composable
private fun Note(text: String) = DeckText(text, DeckType.Label, Modifier.padding(horizontal = DeckSpace.S.u), lines = 6)

@Composable
private fun OnOff(label: String, setting: Setting<Boolean>) {
    val context = LocalContext.current
    DeckToggle(label, setting.value, Modifier.fillMaxWidth()) { setting.choose(context, it) }
}

@Composable
private fun <T : Any> OneOf(label: String, setting: Setting<T>, vararg options: Pair<T, String>) {
    val context = LocalContext.current
    DeckChoices(label, options.map { it.second }, options.indexOfFirst { it.first == setting.value }) {
        setting.choose(context, options[it].first)
    }
}

@Composable
private fun Percent(label: String, setting: Setting<Int>, allowed: IntRange, enabled: Boolean = true) {
    val context = LocalContext.current
    val span = allowed.last - allowed.first
    fun of(share: Float) = allowed.first + (share * span).roundToInt()
    Column(Modifier.padding(horizontal = DeckSpace.S.u)) {
        DeckText("$label: ${setting.value}%", DeckType.Body, color = if (enabled) Deck.Text else Deck.Off)
        DeckSlider(
            // Without a line while it does not count.
            ((setting.value - allowed.first).toFloat() / span).takeIf { enabled }, label, enabled = enabled, said = "${setting.value} percent",
            onMove = { setting.choose(context, of(it), done = false) }, onDone = { setting.choose(context, of(it)) }
        )
    }
}

/** What Android says, and the way to Android's own page. This page never asks for a permission itself. */
@Composable
private fun Android(title: String, state: String, onOpen: () -> Unit) =
    DeckListRow(title, state, tapLabel = "Open Android's settings", onTap = onOpen)

// ---- The pages ----

@Composable
private fun DisplayPage() {
    val context = LocalContext.current
    OnOff("Use a brightness of its own", DeckSettings.ownBrightness)
    Percent("Brightness", DeckSettings.brightness, DeckSettings.BRIGHTNESS, DeckSettings.ownBrightness.value)
    Note(
        if (DeckSettings.ownBrightness.value) "Only while a TOUR DECK page is on the screen. The phone's own brightness is not changed."
        else "Now the phone decides, with its automatic brightness if that is on."
    )
    OneOf(
        "Keep the dashboard on", DeckSettings.keepAwake,
        KeepAwake.Always to "Always", KeepAwake.Navigating to "With a route", KeepAwake.Phone to "As the phone"
    )
    OneOf(
        "Top of the phone points", DeckSettings.screenSide,
        ScreenSide.Both to "Either way", ScreenSide.TopLeft to "Left", ScreenSide.TopRight to "Right"
    )
    OneOf("Text size", DeckSettings.textSize, TextSize.Phone to "As the phone", TextSize.Large to "Large", TextSize.Largest to "Largest")
    Note("Largest counts on pages. The dashboard stops at Large, so nothing is cut off.")
    OnOff("Reduce motion", DeckSettings.reduceMotion)
    Android("Android's display settings", "Automatic brightness, screen timeout, animations") {
        context.open(Intent(Settings.ACTION_DISPLAY_SETTINGS))
    }
}

@Composable
private fun DashboardPage() {
    OneOf("Speed in", DeckSettings.speedUnit, *SpeedUnit.entries.map { it to it.label }.toTypedArray())
    OnOff("Music card", DeckSettings.musicCard)
    OnOff("Weather card", DeckSettings.weatherCard)
    OnOff("\"Where to?\" card on the map", DeckSettings.searchCard)
    Note("The speed, the map, the odometer and the directions of a running route always stay. Calls still show their card.")
}

@Composable
private fun NavigationPage() {
    val context = LocalContext.current
    // Also ends a sentence that is being spoken.
    DeckToggle("Spoken directions", !Nav.muted, Modifier.fillMaxWidth()) { Nav.mute(context, !it) }
    Percent("Voice volume", DeckSettings.voiceVolume, DeckSettings.VOICE_VOLUME, !Nav.muted)
    Note("A part of the phone's music volume.")
    OneOf("Distances in", DeckSettings.distanceUnit, DistanceUnit.Kilometres to "Kilometres", DistanceUnit.Miles to "Miles")
    Note("On the dashboard, in Trips and for the voice. The fuel log stays in kilometres.")
    OneOf("The map shows on top", DeckSettings.mapUp, MapUp.Heading to "Where you ride", MapUp.North to "North")
    OnOff("Find a new route by itself", DeckSettings.reroute)
    Note("Off: when you leave the route, it stays as it is and guidance waits until you are back on it.")
    val offered = Routing.profiles
    if (offered.size > 1) DeckChoices("Routes for", offered.map { it.label }, offered.indexOf(Nav.profile)) {
        Nav.travelAs(context, offered[it])
    } else Note("Routes are made for: ${Nav.profile.label}. The route service offers nothing else.")
}

@Composable
private fun AudioPage(host: SettingsHost, looks: Int) {
    val context = LocalContext.current
    OneOf(
        "Music while a direction is spoken", DeckSettings.voiceOverMusic,
        VoiceOverMusic.Lower to "Lower it", VoiceOverMusic.Pause to "Pause it"
    )
    Note("The music app follows this wish in its own way. During a call nothing is spoken.")
    OnOff("Album picture on the music card", DeckSettings.albumPicture)
    val music = remember(looks) { context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context) }
    Android("Song names and pictures", if (music) "Allowed" else "Not allowed. Needs notification access; no notification is read") {
        MediaHub.openAccessSettings(context)
    }
    OnOff("Names of Bluetooth devices", DeckSettings.deviceNames)
    val bluetooth by BluetoothHub.now.collectAsState()
    DeckListRow("Bluetooth", bluetooth.summary, tapLabel = "Bluetooth details") { host.open(Destination.Bluetooth) }
    Android("Android's Bluetooth settings", "Pair and connect") { context.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
}

@Composable
private fun WeatherPage(host: SettingsHost, looks: Int) {
    val context = LocalContext.current
    OnOff("Weather card", DeckSettings.weatherCard)
    OneOf("Temperature in", DeckSettings.temperatureUnit, *TemperatureUnit.entries.map { it to it.label }.toTypedArray())
    OneOf(
        "New forecast at most every", DeckSettings.weatherEvery, WeatherEvery.HalfHour to "30 minutes", WeatherEvery.Hour to "60 minutes"
    )
    Note("Only while the dashboard is open. The weather service allows no shorter time. Without the card, only its page asks.")
    val place = remember(looks) { placeForWeather(context) }
    Android("Location for the weather", place.first) { place.second(context) }
    DeckListRow("Forecast", "Open the weather page") { host.open(Destination.Weather) }
}

/** In words, and where it can be changed. */
private fun placeForWeather(context: Context): Pair<String, (Context) -> Unit> {
    val fine = Access.has(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val rough = Access.has(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    val on = LocationManagerCompat.isLocationEnabled(context.getSystemService(android.location.LocationManager::class.java))
    val app: (Context) -> Unit = { Access.openSettings(it) }
    return when {
        !fine && !rough -> "Not allowed. Without a place there is no weather. An approximate one is enough" to app
        !on -> "Location is off on this phone. Without a place there is no weather" to
            { it.open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        fine -> "Allowed. Only a place rounded to about 1 km is sent" to app
        else -> "Allowed, approximate. That is enough for the weather" to app
    }
}

@Composable
private fun SelfAutoPage(host: SettingsHost) {
    OnOff("Connect again when a session breaks off", DeckSettings.reconnect)
    Note("On this phone only, a few times and never over the dashboard. Off: it waits until you tap Self Auto.")
    host.receiver.forEach { choice -> DeckChoices(choice.title, choice.options, choice.chosen, onPick = choice::choose) }
    Note("These count from the next time Android Auto starts.")
    DeckListRow("Android Auto settings", "Its own page, with the head unit server", onTap = host.openAndroidAuto)
}

/** What TOUR DECK can use, and why. */
private enum class Allowed(val title: String, val why: String, val permission: String, val since: Int = 0) {
    Location("Location", "speed, map, trips and weather", Manifest.permission.ACCESS_FINE_LOCATION),
    Notifications("Notifications", "the notice that a ride is recorded", "android.permission.POST_NOTIFICATIONS", Build.VERSION_CODES.TIRAMISU),
    Bluetooth("Nearby devices", "which Bluetooth device is connected", AndroidBluetooth.CONNECT, Build.VERSION_CODES.S),
    Microphone("Microphone", "voice commands in Self Auto", Manifest.permission.RECORD_AUDIO),
    Calls("Phone", "a call on the dashboard", Manifest.permission.READ_PHONE_STATE),
    Contacts("Contacts", "names on the Phone page", Manifest.permission.READ_CONTACTS)
}

@Composable
private fun GeneralPage(looks: Int, onReset: () -> Unit) {
    val context = LocalContext.current
    DeckSectionHeader("Permissions")
    Allowed.entries.filter { Build.VERSION.SDK_INT >= it.since }.forEach {
        val has = remember(looks) { Access.has(context, it.permission) }
        Android(it.title, (if (has) "Allowed" else "Not allowed") + ". For ${it.why}") { Access.openSettings(context) }
    }
    Note("This page only shows them. Android changes them, and TOUR DECK works without each of them as far as it can.")
    DeckSectionHeader("Start again")
    DeckButton("Reset all settings", Modifier.fillMaxWidth(), onTap = onReset)
    Note("Trips, the odometer and the fuel log are never touched by this.")
}

@Composable
private fun AboutPage(host: SettingsHost) {
    DeckInfoRow("TOUR DECK", host.version)
    Note("No ads, no tracking and no account. Your trips and odometer stay on this phone. Only these settings go into your own Android backup, if you use it.")
    Note(
        "What leaves the phone: a rounded place to the weather service, what you search for, and the start and end of a route " +
            "to their services, and the part of the map you look at."
    )
    DeckListRow("Licences and credits", "The makers of the parts TOUR DECK is built with") { host.open(Destination.About) }
}

/** Not every phone has every page. Android's first settings page is always there. */
private fun Context.open(page: Intent) { tryOpen(page) || tryOpen(Intent(Settings.ACTION_SETTINGS)) }
