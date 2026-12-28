package app.tourdeck

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val Panel = Color(0xFF1C1F24)
private val Accent = Color(0xFF7CC4FF)

class MainActivity : ComponentActivity() {
    private var speedKmh by mutableIntStateOf(0)
    private var tripMetres by mutableFloatStateOf(0f)
    private var last: Location? = null

    private val listener = LocationListener { here ->
        // Ignore weak fixes so the trip distance does not drift while parked.
        if (here.accuracy > 30f) return@LocationListener
        speedKmh = if (here.hasSpeed()) (here.speed * 3.6f).roundToInt() else 0
        val previous = last
        if (previous == null) {
            last = here
        } else if (speedKmh > 3) {
            tripMetres += previous.distanceTo(here)
            last = here
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
                val askLocation = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { startLocation() }
                LaunchedEffect(Unit) {
                    if (!hasLocation()) askLocation.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
                Dashboard(speedKmh, tripMetres / 1000f)
            }
        }
        // Must come after setContent: the window has no insets controller before that.
        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onStart() {
        super.onStart()
        startLocation()
    }

    override fun onStop() {
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        last = null
        super.onStop()
    }

    private fun hasLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun startLocation() {
        if (!hasLocation()) return
        val manager = getSystemService(LocationManager::class.java)
        manager.removeUpdates(listener)
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
    }
}

@Composable
private fun Dashboard(speedKmh: Int, tripKm: Float) {
    val context = LocalContext.current
    var time by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
            date = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now)
            battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
            delay(1000)
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$time   $date", color = Color.White, fontSize = 20.sp)
            Text("Battery $battery%", color = Color.White, fontSize = 20.sp)
        }

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight().background(Panel, RoundedCornerShape(24.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("$speedKmh", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Bold)
                Text("km/h", color = Accent, fontSize = 20.sp)
                Text("Trip %.1f km".format(tripKm), color = Color.LightGray, fontSize = 18.sp)
            }
            Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Buttons(
                    Modifier.weight(1f),
                    "Previous" to { context.mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                    "Play / Pause" to { context.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
                    "Next" to { context.mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
                )
                Buttons(
                    Modifier.weight(1f),
                    "Maps" to { context.open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)) },
                    "Phone" to { context.open(Intent(Intent.ACTION_DIAL)) },
                    "Music" to { context.open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)) }
                )
            }
        }
    }
}

@Composable
private fun Buttons(modifier: Modifier, vararg items: Pair<String, () -> Unit>) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { (label, action) ->
            Button(
                onClick = action,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Color.White),
                contentPadding = PaddingValues(4.dp)
            ) { Text(label, fontSize = 18.sp) }
        }
    }
}

private fun Context.mediaKey(code: Int) {
    val audio = getSystemService(AudioManager::class.java)
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(this, "No app found for this", Toast.LENGTH_SHORT).show() }
}
