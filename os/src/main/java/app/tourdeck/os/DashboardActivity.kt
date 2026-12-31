package app.tourdeck.os

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnPreDraw
import app.tourdeck.os.design.*

/** TOUR DECK OS, the first screen of the app. */
class DashboardActivity : ComponentActivity() {
    private val host get() = TourDeckOs.host
    private var boot: BootView? = null
    private var booting by mutableStateOf(false)
    /** The question about the place was shown by itself. Android may make this screen anew before that, even at the first start. */
    private var asked = false
    /** Another screen of the app sent the rider to this page. */
    private var wanted by mutableStateOf<Destination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) wanted = pageIn(intent)
        asked = savedInstanceState?.getBoolean(ASKED) == true
        DeckSettings.load(this)
        DeckDisplay.apply(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Only for a start from the launcher: not after a recreation, and not on the way back from Self Auto.
        if (savedInstanceState == null && intent.action == Intent.ACTION_MAIN && !host.selfAutoRunning) {
            booting = true
            boot = BootView(this) {
                boot = null
                booting = false
                // Android's own mark for "ready to use"; shows in its startup log.
                reportFullyDrawn()
            }
        }
        setContent {
            DeckDisplay.Follow(this)
            DeckDisplay.KeepOn(this, Nav.phase == Nav.Phase.Driving)
            DeckTheme {
                val ask = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    Access.onAnswer(this, it)
                    host.startDrive()
                    Drive.check(this)
                    WeatherHub.refresh()
                }
                // A question of its own, only after a tap, and nothing about the location comes with it.
                val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    Access.onAnswer(this, mapOf(AndroidBluetooth.CONNECT to it))
                    BluetoothHub.check()
                }
                // Asks by itself until there was an answer. After a no, only a tap on the map asks again.
                LaunchedEffect(booting) {
                    if (!booting && !asked && !canUseGps() && !Access.wasAnswered(this@DashboardActivity, GPS)) {
                        asked = true
                        ask.launch(needed())
                    }
                }
                Dashboard(
                    { if (Access.onlyInSettings(this, GPS)) Access.openSettings(this) else ask.launch(needed()) },
                    {
                        if (Access.onlyInSettings(this, AndroidBluetooth.CONNECT)) Access.openSettings(this)
                        else askBluetooth.launch(AndroidBluetooth.CONNECT)
                    },
                    ::onMapReady, wanted
                ) { wanted = null }
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // The theme's flag has done its work. Left on, it would keep old Android from making room for the keyboard.
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        host.onDashboardCreated(this)
        // Only fills in what the end of the process has taken; a running route stays as it is.
        Nav.load(this)
        Nav.restore(this, savedInstanceState?.getBundle(ROUTE))
        Nav.lookForCutOff(this)
        boot?.let {
            addContentView(it, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            it.doOnPreDraw { boot?.done(BootStep.DashboardDrawn) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pageIn(intent)?.let { wanted = it }
    }

    private fun pageIn(intent: Intent) = intent.getStringExtra(PAGE)?.let(Destination::pageOf)

    private fun onMapReady() {
        boot?.done(BootStep.MapReady)
        // The first quiet moment of the main thread: the fade to the dashboard will be smooth.
        Looper.myQueue().addIdleHandler {
            boot?.done(BootStep.Settled)
            false
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBundle(ROUTE, Nav.save())
        out.putBoolean(ASKED, asked)
    }

    private fun canUseGps() = Access.has(this, GPS)

    private fun needed() = buildList {
        add(GPS)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    override fun onStart() {
        super.onStart()
        Drive.refreshTrip()
        if (canUseGps()) host.startDrive()
        SystemStatus.start(this)
        BluetoothHub.start(this)
        CallHub.start(this)
        MediaHub.start(this)
        WeatherHub.start(this)
    }

    override fun onResume() {
        super.onResume()
        host.onDashboardResumed()
    }

    override fun onStop() {
        boot?.remove()
        WeatherHub.stop(this)
        MediaHub.stop(this)
        CallHub.stop(this)
        BluetoothHub.stop(this)
        SystemStatus.stop(this)
        host.onDashboardStopped()
        super.onStop()
    }

    companion object {
        internal const val PAGE = "app.tourdeck.os.PAGE"
        private const val GPS = Manifest.permission.ACCESS_FINE_LOCATION
        private const val ROUTE = "route"
        private const val ASKED = "asked"
    }
}

@Composable
private fun Dashboard(
    onAllow: () -> Unit, onAllowBluetooth: () -> Unit, onMapReady: () -> Unit, wanted: Destination?, onWantedOpen: () -> Unit
) {
    val activity = LocalActivity.current ?: return
    val host = TourDeckOs.host
    val outside: (Destination) -> Boolean = remember(activity) { { host.open(activity, it) } }
    val nav = rememberSaveable(saver = remember(outside) { DeckNavigator.saver(outside) }) {
        DeckNavigator(openOutside = outside)
    }
    LifecycleResumeEffect(nav) {
        nav.onShown()
        onPauseOrDispose {}
    }
    LaunchedEffect(wanted) {
        if (wanted != null) {
            nav.onShown()
            nav.open(wanted)
            onWantedOpen()
        }
    }
    // Self Auto may be underneath; Back must leave the app, not uncover it.
    BackHandler { if (!nav.back()) activity.moveTaskToBack(true) }
    val screen = nav.current
    val turn = rememberPageTurn(screen)
    val drawn = turn.shown
    val call by CallHub.now.collectAsState()
    val searching = nav.searching
    // After a crash. Whoever searches already wants to go somewhere else.
    val cutOff = Nav.cutOff.takeIf { !searching }
    // What was typed or scrolled on a page is still there on the way back to it.
    val pages = rememberSaveableStateHolder()
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Deck.Night)) {
        val left = with(density) { sides.getLeft(this, direction).toDp() }
        val free = maxWidth - left - with(density) { sides.getRight(this, direction).toDp() }
        val height = maxHeight
        val window = DpSize(maxWidth, maxHeight)
        val music = DeckSettings.musicCard.value
        // A call has its card there, whatever the rider chose for quiet times. While it rings, it may not cover the speed.
        val lower = DeckSettings.weatherCard.value || call.ongoing || (call.ringing && !music)
        val weatherSeen = DeckSettings.weatherCard.value || screen == Destination.Weather
        SideEffect { WeatherHub.looked = weatherSeen }
        val layout = remember(free, height, music, lower) { DeckLayout.of(free.value, height.value, music, lower) }
        DeckTheme(layout.unit) {
            Spacer(Modifier.fillMaxSize().deckBackground())
            Box(Modifier.fillMaxSize().deckBehind(searching || cutOff != null).windowInsetsPadding(sides)) {
                Header(Modifier.at(layout.header)) { nav.open(Destination.Bluetooth) }
                Rail(screen, Modifier.at(layout.rail)) { nav.open(it) }
                // One map for both sizes. It stays loaded behind the other screens, so returning to it is instant.
                val full = drawn != Destination.Home
                val area = if (full) layout.page else layout.map
                val place = DeckPlace(DpOffset(left + area.x.dp, area.y.dp), window)
                val showing = drawn == Destination.Home || drawn == Destination.Navigation
                Box(Modifier.at(area).deckBehind(!showing)) {
                    MapPane(Modifier.fillMaxSize(), full, !showing || searching, place, onAllow, onMapReady)
                    if (showing) {
                        NavOverlay(full, nav::search) { nav.open(Destination.Navigation) }
                    }
                }
                // Hides the map behind the other pages, and while it takes its new size.
                if (!showing || turn.moving) Spacer(
                    Modifier.at(area).then(if (showing) turn.veil() else Modifier).deckCover(place).pointerInput(Unit) {}
                )
                if (drawn == Destination.Home) Box(turn.page().fillMaxSize()) {
                    Speed(Modifier.at(layout.gauge))
                    if (music) MusicCard(
                        Modifier.at(layout.music), layout.music.width >= ROOM_FOR_ART && DeckSettings.albumPicture.value
                    )
                    if (call.ongoing) OngoingCall(call, Modifier.at(layout.weather), CallHub::end, CallHub::showPhone)
                    else if (DeckSettings.weatherCard.value) WeatherCard(TourDeckOs.weather.now, Modifier.at(layout.weather)) { nav.open(Destination.Weather) }
                    RideBar(Modifier.at(layout.ride)) { nav.open(Destination.Trips) }
                }
                // The empty pointerInput stops touches from reaching the map underneath.
                if (!showing) DeckTextScale(DeckType.MOST_ON_PAGES) {
                    val cover = Modifier.at(area).then(turn.page(clip = true)).pointerInput(Unit) {}
                    pages.SaveableStateProvider(drawn.name) { when (drawn) {
                        Destination.Music -> MusicScreen(cover)
                        Destination.Apps -> AppsScreen(cover) { nav.open(it) }
                        Destination.Phone -> PhoneScreen(cover)
                        Destination.Weather -> WeatherScreen(TourDeckOs.weather, cover, onAllow)
                        Destination.Bluetooth -> BluetoothScreen(BluetoothHub.now.collectAsState().value, cover, onAllowBluetooth)
                        else -> Unit
                    } }
                }
            }
            // Over everything: the keyboard needs the room.
            if (searching) DeckTextScale(DeckType.MOST_ON_PAGES) {
                SearchScreen(
                    Modifier.fillMaxSize().deckCover(DeckPlace(DpOffset.Zero, window)).pointerInput(Unit) {}
                        .windowInsetsPadding(sides),
                    nav::closeSearch
                )
            }
            if (cutOff != null) DeckDialog(
                "Continue to ${cutOff.name.ifEmpty { "your destination" }}?",
                "TOUR DECK closed while it was guiding you. The route is worked out again from where you are now.",
                "Continue", "Not now", Modifier.windowInsetsPadding(sides), { Nav.goOn(activity, false) }
            ) { Nav.goOn(activity, true) }
            if (call.ringing) Box(Modifier.fillMaxSize().windowInsetsPadding(sides)) {
                val headset = BluetoothHub.now.collectAsState().value.forCalls
                IncomingCall(call, headset, Modifier.at(layout.call), CallHub::answer, CallHub::reject, CallHub::showPhone)
            }
        }
    }
}

internal fun whyNoSpeed(gps: Drive.Gps) = when (gps) {
    Drive.Gps.NotAllowed -> "Location not allowed"
    Drive.Gps.Off -> "Location is off"
    Drive.Gps.Searching -> "Searching for GPS"
    Drive.Gps.Weak -> "GPS signal is weak"
    Drive.Gps.Lost -> "GPS signal lost"
    // The place is known, but the last speed is too old or was none.
    Drive.Gps.Live -> "Waiting for the speed"
}

/** Reads the speed on its own, so a new one redraws the gauge and nothing around it. */
@Composable
private fun Speed(modifier: Modifier) {
    val shown by remember { derivedStateOf { Drive.speed?.let(SpeedUnit.current::of) } }
    Speedometer(shown, whyNoSpeed(Drive.gps), modifier, SpeedUnit.current)
}
