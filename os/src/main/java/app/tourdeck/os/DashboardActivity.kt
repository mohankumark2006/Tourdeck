package app.tourdeck.os

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnPreDraw
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Panel = Color(0xFF1C1F24)
val Accent = Color(0xFF7CC4FF)
private val Button = Color(0xFF2B3038)

enum class Screen(val label: String, val icon: Int) {
    Home("Home", R.drawable.os_ic_home),
    Map("Map", R.drawable.os_ic_map),
    Music("Music", R.drawable.os_ic_music),
    Phone("Phone", R.drawable.os_ic_phone)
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
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
                val ask = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { host.startDrive() }
                LaunchedEffect(booting) {
                    if (!booting && savedInstanceState == null && !canUseGps()) ask.launch(needed())
                }
                Tourdeck({ host.openSelfAuto(this) }, { host.openSettings(this) }, ::onMapReady)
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
        MediaHub.start(this)
    }

    override fun onResume() {
        super.onResume()
        host.onDashboardResumed()
    }

    override fun onStop() {
        boot?.remove()
        MediaHub.stop(this)
        super.onStop()
    }
}

@Composable
private fun Tourdeck(onSelfAuto: () -> Unit, onSettings: () -> Unit, onMapReady: () -> Unit) {
    var screen by remember { mutableStateOf(Screen.Home) }
    var searching by remember { mutableStateOf(false) }
    val activity = LocalActivity.current
    BackHandler {
        when {
            searching -> searching = false
            screen != Screen.Home -> screen = Screen.Home
            // Self Auto may be underneath; Back must leave the app, not uncover it.
            else -> activity?.moveTaskToBack(true)
        }
    }
    Row(
        Modifier.fillMaxSize().background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        SideBar(screen, onSelfAuto, onSettings) {
            searching = false
            screen = it
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxSize()) {
                // The map stays loaded behind the other screens, so returning to it is instant.
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    MapPane(Modifier.fillMaxSize(), onMapReady)
                    SpeedBadge(Modifier.align(Alignment.TopStart).padding(12.dp))
                    NavOverlay { searching = true }
                }
                if (screen == Screen.Home) Column(
                    Modifier.width(280.dp).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MusicCard(Modifier.weight(1.2f).fillMaxWidth())
                    TripCard(Modifier.weight(1f).fillMaxWidth())
                }
            }
            // The empty pointerInput stops touches from reaching the map underneath.
            val cover = Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {}
            if (screen == Screen.Music) MusicScreen(cover)
            if (screen == Screen.Phone) PhoneScreen(cover)
            if (searching) SearchScreen(cover) { searching = false }
        }
    }
}

@Composable
private fun SideBar(current: Screen, onSelfAuto: () -> Unit, onSettings: () -> Unit, onPick: (Screen) -> Unit) {
    val context = LocalContext.current
    var time by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            time = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
            battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
            delay(1000)
        }
    }
    Column(
        Modifier.width(84.dp).fillMaxHeight().background(Color(0xFF0E1013)).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(time, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Screen.entries.forEach { item ->
            SideButton(item.icon, item.label, item == current) { onPick(item) }
        }
        SideButton(R.drawable.os_ic_car, "Self Auto", false, onSelfAuto)
        SideButton(R.drawable.os_ic_settings, "Settings", false, onSettings)
        Text("$battery%", color = if (battery <= 20) Color(0xFFFF8A80) else Color.LightGray, fontSize = 16.sp)
    }
}

@Composable
private fun SideButton(icon: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) Accent else Button).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), label, Modifier.size(28.dp), if (selected) Color.Black else Color.White) }
}

@Composable
private fun SpeedBadge(modifier: Modifier) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    // An old speed is worse than none, for example inside a tunnel.
    val live = Drive.lastFixAt > 0 && now - Drive.lastFixAt < 5000
    Column(
        modifier.background(Panel, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (live) "${Drive.speedKmh}" else "--", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
        Text("km/h", color = Accent, fontSize = 16.sp)
    }
}

@Composable
private fun TripCard(modifier: Modifier) {
    val minutes = Drive.movingMs / 60_000
    Column(
        modifier.background(Panel, RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text("%.1f km".format(Drive.metres / 1000f), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            "${minutes / 60} h ${minutes % 60} min  ·  avg ${Drive.averageKmh} km/h",
            color = Color.LightGray, fontSize = 16.sp, maxLines = 1
        )
        BigButton("Reset trip", Modifier.fillMaxWidth().height(48.dp)) {
            TourDeckOs.host.resetTrip()
            Drive.refreshTrip()
        }
    }
}

@Composable
private fun MusicCard(modifier: Modifier) {
    Column(
        modifier.background(Panel, RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Artwork(64.dp)
            SongText(18, TextAlign.Start)
        }
        PlayerButtons(56.dp)
    }
}

@Composable
private fun MusicScreen(modifier: Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    // Follow the phone's volume keys too.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        }
    }
    Row(
        modifier.padding(24.dp), Arrangement.spacedBy(32.dp), Alignment.CenterVertically
    ) {
        Artwork(240.dp)
        Column(
            Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally
        ) {
            SongText(30, TextAlign.Center)
            SeekBar()
            PlayerButtons(72.dp)
            Slider(
                volume, {
                    volume = it
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0)
                },
                valueRange = 0f..max.toFloat(), steps = (max - 1).coerceAtLeast(0)
            )
            Text("Volume", color = Color.LightGray, fontSize = 16.sp)
        }
    }
}

private fun clock(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

@Composable
private fun SeekBar() {
    val length = MediaHub.durationMs
    if (length <= 0) return
    var position by remember { mutableLongStateOf(MediaHub.positionMs()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) position = MediaHub.positionMs()
            delay(500)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(clock(position), color = Color.LightGray, fontSize = 16.sp)
        Slider(
            position.toFloat(),
            {
                dragging = true
                position = it.toLong()
            },
            Modifier.weight(1f), valueRange = 0f..length.toFloat(),
            onValueChangeFinished = {
                MediaHub.seekTo(position)
                dragging = false
            }
        )
        Text(clock(length), color = Color.LightGray, fontSize = 16.sp)
    }
}

@Composable
private fun Artwork(size: Dp) {
    val art = MediaHub.art
    Box(
        Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(Button),
        contentAlignment = Alignment.Center
    ) {
        if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(R.drawable.os_ic_music), null, Modifier.size(size / 2), Accent)
    }
}

@Composable
private fun SongText(size: Int, align: TextAlign) {
    val context = LocalContext.current
    if (!MediaHub.hasAccess) {
        BigButton("Allow song info", Modifier.height(56.dp)) {
            context.startActivity(MediaHub.accessSettings(context))
        }
        return
    }
    Column {
        Text(
            MediaHub.title.ifEmpty { "Nothing playing" }, Modifier.fillMaxWidth(), Color.White, fontSize = size.sp,
            fontWeight = FontWeight.Bold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            MediaHub.artist, Modifier.fillMaxWidth(), Color.LightGray, fontSize = (size * 0.8f).sp,
            textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlayerButtons(size: Dp) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        listOf(
            Triple(R.drawable.os_ic_previous, "Previous", KeyEvent.KEYCODE_MEDIA_PREVIOUS),
            Triple(
                if (MediaHub.playing) R.drawable.os_ic_pause else R.drawable.os_ic_play,
                if (MediaHub.playing) "Pause" else "Play", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            ),
            Triple(R.drawable.os_ic_next, "Next", KeyEvent.KEYCODE_MEDIA_NEXT)
        ).forEach { (icon, label, key) ->
            Box(
                Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(Button)
                    .clickable { MediaHub.key(context, key) },
                contentAlignment = Alignment.Center
            ) { Icon(painterResource(icon), label, Modifier.size(size * 0.6f), Color.White) }
        }
    }
}

@Composable
fun BigButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(Button).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 20.sp, maxLines = 1) }
}
