package app.tourdeck.os

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnPreDraw
import app.tourdeck.os.design.*

enum class Screen(val label: String, val icon: Int, val inRail: Boolean = true) {
    Home("Home", R.drawable.os_ic_home),
    Map("Navigation", R.drawable.os_ic_navigate),
    Music("Music", R.drawable.os_ic_music),
    Apps("Apps", R.drawable.os_ic_apps),
    Settings("Settings", R.drawable.os_ic_settings),
    Phone("Phone", R.drawable.os_ic_phone, inRail = false)
}

/** TOUR DECK OS, the first screen of the app. */
class DashboardActivity : ComponentActivity() {
    private val host get() = TourDeckOs.host
    private var boot: BootView? = null
    private var booting by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
            DeckTheme {
                val ask = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    host.startDrive()
                    Drive.check(this)
                }
                LaunchedEffect(booting) {
                    if (!booting && savedInstanceState == null && !canUseGps()) ask.launch(needed())
                }
                Dashboard({ ask.launch(needed()) }, ::onMapReady)
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // The theme's flag has done its work. Left on, it would keep old Android from making room for the keyboard.
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        host.onDashboardCreated(this)
        boot?.let {
            addContentView(it, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            it.doOnPreDraw { boot?.done(BootStep.DashboardDrawn) }
        }
    }

    private fun onMapReady() {
        boot?.done(BootStep.MapReady)
        // The first quiet moment of the main thread: the fade to the dashboard will be smooth.
        Looper.myQueue().addIdleHandler {
            boot?.done(BootStep.Settled)
            false
        }
    }

    private fun canUseGps() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun needed() = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    override fun onStart() {
        super.onStart()
        Drive.refreshTrip()
        if (canUseGps()) host.startDrive()
        SystemStatus.start(this)
        MediaHub.start(this)
    }

    override fun onResume() {
        super.onResume()
        host.onDashboardResumed()
    }

    override fun onStop() {
        boot?.remove()
        MediaHub.stop(this)
        SystemStatus.stop()
        super.onStop()
    }
}

@Composable
private fun Dashboard(onAllow: () -> Unit, onMapReady: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current ?: return
    val host = TourDeckOs.host
    BackHandler {
        when {
            searching -> searching = false
            screen == Screen.Phone -> screen = Screen.Apps
            screen != Screen.Home -> screen = Screen.Home
            // Self Auto may be underneath; Back must leave the app, not uncover it.
            else -> activity.moveTaskToBack(true)
        }
    }
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Deck.Night)) {
        val left = with(density) { sides.getLeft(this, direction).toDp() }
        val free = maxWidth - left - with(density) { sides.getRight(this, direction).toDp() }
        val height = maxHeight
        val window = DpSize(maxWidth, maxHeight)
        val layout = remember(free, height) { DeckLayout.of(free.value, height.value) }
        DeckTheme(layout.unit) {
            Spacer(Modifier.fillMaxSize().deckBackground())
            Box(Modifier.fillMaxSize().deckBehind(searching).windowInsetsPadding(sides)) {
                Header(Modifier.at(layout.header))
                Rail(screen, Modifier.at(layout.rail)) {
                    searching = false
                    if (it == Screen.Settings) host.openSettings(activity) else screen = it
                }
                // One map for both sizes. It stays loaded behind the other screens, so returning to it is instant.
                val full = screen != Screen.Home
                val area = if (full) layout.page else layout.map
                val place = DeckPlace(DpOffset(left + area.x.dp, area.y.dp), window)
                val showing = screen == Screen.Home || screen == Screen.Map
                Box(Modifier.at(area).deckBehind(!showing)) {
                    MapPane(Modifier.fillMaxSize(), full, place, onAllow, onMapReady)
                    if (showing) {
                        NavOverlay(full, { searching = true }) { screen = Screen.Map }
                    }
                }
                if (screen == Screen.Home) {
                    Speed(Modifier.at(layout.gauge))
                    MusicCard(Modifier.at(layout.music), layout.music.width >= ROOM_FOR_ART)
                    WeatherCard(
                        TourDeckOs.weather?.now ?: Weather.Unavailable("Weather unavailable"), Modifier.at(layout.weather)
                    )
                    RideBar(Modifier.at(layout.ride)) { host.openTrips(activity) }
                }
                // The empty pointerInput stops touches from reaching the map underneath.
                if (!showing) DeckTextScale(DeckType.MOST_ON_PAGES) {
                    val cover = Modifier.at(area).deckCover(place).pointerInput(Unit) {}
                    when (screen) {
                        Screen.Music -> MusicScreen(cover)
                        Screen.Apps -> AppsScreen(
                            cover, { host.openSelfAuto(activity) }, { screen = Screen.Phone },
                            { host.openTrips(activity) }, { host.openFuel(activity) }
                        )
                        Screen.Phone -> PhoneScreen(cover)
                        else -> Unit
                    }
                }
            }
            // Over everything: the keyboard needs the room.
            if (searching) DeckTextScale(DeckType.MOST_ON_PAGES) {
                SearchScreen(
                    Modifier.fillMaxSize().deckCover(DeckPlace(DpOffset.Zero, window)).pointerInput(Unit) {}
                        .windowInsetsPadding(sides)
                ) { searching = false }
            }
        }
    }
}

/** Reads the speed on its own, so a new one redraws the gauge and nothing around it. */
@Composable
private fun Speed(modifier: Modifier) {
    val gps = Drive.gps
    Speedometer(
        if (gps == Drive.Gps.Live) Drive.speedKmh else null,
        when (gps) {
            Drive.Gps.NotAllowed -> "Location not allowed"
            Drive.Gps.Off -> "Location is off"
            Drive.Gps.Lost -> "GPS signal lost"
            else -> "Searching for GPS"
        }, modifier
    )
}
