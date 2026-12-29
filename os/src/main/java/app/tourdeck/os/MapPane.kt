package app.tourdeck.os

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
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point as GeoPoint

private const val STYLE = "https://tiles.openfreemap.org/styles/fiord"

private fun drawRoute(style: Style, route: Route?) {
    var source = style.getSourceAs<GeoJsonSource>("route")
    if (source == null) {
        source = GeoJsonSource("route")
        style.addSource(source)
        val layer = LineLayer("route", "route").withProperties(
            lineColor("#7CC4FF"), lineWidth(8f),
            lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
        )
        // Under the first text layer, so road names stay readable on top of the route.
        val labels = style.layers.firstOrNull { it is org.maplibre.android.style.layers.SymbolLayer }
        if (labels != null) style.addLayerBelow(layer, labels.id) else style.addLayer(layer)
    }
    if (route == null) source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
    else source.setGeoJson(LineString.fromLngLats(route.points.map { GeoPoint.fromLngLat(it.lng, it.lat) }))
}

@Composable
fun MapPane(modifier: Modifier = Modifier, onReady: () -> Unit = {}) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var following by remember { mutableStateOf(true) }
    var positioned by remember { mutableStateOf(false) }

    val view = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { ready ->
                ready.setStyle(STYLE) { style = it }
                ready.uiSettings.isCompassEnabled = false
                ready.cameraPosition = CameraPosition.Builder().target(LatLng(20.6, 78.9)).zoom(3.5).build()
                ready.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) following = false
                }
                map = ready
                onReady()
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

    val here = Drive.location
    val route = Nav.route
    LaunchedEffect(style, route) { style?.let { drawRoute(it, route) } }

    // Show the whole route once, before the trip starts.
    val previewing = Nav.phase == Nav.Phase.Preview && route != null
    LaunchedEffect(map, previewing, route) {
        if (previewing) {
            val bounds = LatLngBounds.Builder().includes(route.points.map { LatLng(it.lat, it.lng) }).build()
            map?.easeCamera(CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, 150, 120, 150, 420), 800)
        } else following = true
    }

    LaunchedEffect(map, here, following, previewing) {
        val target = map ?: return@LaunchedEffect
        if (here == null || !following || previewing) return@LaunchedEffect
        val driving = Nav.phase == Nav.Phase.Driving
        val heading = if (here.hasBearing() && Drive.speedKmh > 5) here.bearing.toDouble()
            else target.cameraPosition.bearing
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(LatLng(here.latitude, here.longitude))
                .zoom(if (driving) 16.5 else 15.5).tilt(if (driving) 45.0 else 0.0).bearing(heading)
                // The route preview leaves its padding behind, which would shift the marker off the road.
                .padding(0.0, 0.0, 0.0, 0.0).build()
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
        } else if (following && !previewing) {
            Box(
                Modifier.align(Alignment.Center).size(48.dp).background(Color(0xE6101418), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(painterResource(R.drawable.os_ic_map), "Your position", Modifier.size(32.dp), Accent) }
        } else if (!previewing) {
            Text(
                "Re-centre", color = Color.Black, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterEnd).padding(16.dp)
                    .clip(RoundedCornerShape(28.dp)).background(Accent)
                    .clickable { following = true }.padding(horizontal = 24.dp, vertical = 16.dp)
            )
        }
    }
}
