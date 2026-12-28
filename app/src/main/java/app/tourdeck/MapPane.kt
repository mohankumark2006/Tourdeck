package app.tourdeck

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

private const val STYLE = "https://tiles.openfreemap.org/styles/fiord"

@Composable
fun MapPane(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var following by remember { mutableStateOf(true) }
    var positioned by remember { mutableStateOf(false) }

    val view = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { ready ->
                ready.setStyle(STYLE)
                ready.cameraPosition = CameraPosition.Builder().target(LatLng(20.6, 78.9)).zoom(3.5).build()
                ready.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) following = false
                }
                map = ready
            }
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            view.onDestroy()
        }
    }

    val here = Trip.location
    LaunchedEffect(map, here, following) {
        val target = map ?: return@LaunchedEffect
        if (here == null || !following) return@LaunchedEffect
        val heading = if (here.hasBearing() && Trip.speedKmh > 5) here.bearing.toDouble()
            else target.cameraPosition.bearing
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(LatLng(here.latitude, here.longitude))
                .zoom(15.5).bearing(heading).build()
        )
        // Glide for as long as the gap between GPS fixes, so movement looks continuous.
        if (positioned) target.easeCamera(update, 1000, false) else target.moveCamera(update)
        positioned = true
    }

    Box(modifier) {
        AndroidView({ view }, Modifier.fillMaxSize())
        if (here == null) {
            Text(
                "Waiting for GPS", color = Color.White, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.Center)
                    .background(Panel, RoundedCornerShape(16.dp)).padding(16.dp)
            )
        } else if (following) {
            Box(
                Modifier.align(Alignment.Center).size(48.dp).background(Color(0xE6101418), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(painterResource(R.drawable.ic_map), "Your position", Modifier.size(32.dp), Accent) }
        } else {
            Text(
                "Re-centre", color = Color.Black, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                    .clip(RoundedCornerShape(28.dp)).background(Accent)
                    .clickable { following = true }.padding(horizontal = 24.dp, vertical = 16.dp)
            )
        }
    }
}
