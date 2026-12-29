package app.tourdeck.os

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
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
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.lineBlur
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point as GeoPoint
import kotlin.math.abs

private const val STYLE = "https://tiles.openfreemap.org/styles/dark"

/** Recolours the free dark map to TOUR DECK: near black land, blue-grey roads that grow brighter with their size. */
private fun paint(style: Style) = style.layers.forEach { layer ->
    val id = layer.id
    when (layer) {
        is BackgroundLayer -> layer.setProperties(backgroundColor("#03090D"))
        is FillLayer -> layer.setProperties(
            fillColor(
                when {
                    id == "water" -> "#06222E"
                    id == "building" -> "#0A1A22"
                    "wood" in id || "park" in id -> "#051418"
                    else -> "#040C11"
                }
            )
        )
        is LineLayer -> layer.setProperties(
            lineColor(
                when {
                    "casing" in id || "dashline" in id -> "#081218"
                    "motorway" in id -> "#466B7B"
                    "major" in id -> "#33525F"
                    "minor" in id && "highway" in id -> "#1E343F"
                    "waterway" in id -> "#06222E"
                    "boundary" in id -> "#24485A"
                    else -> "#14262F"
                }
            )
        )
        is SymbolLayer -> layer.setProperties(textColor("#9DB6C2"), textHaloColor("#03090D"))
        else -> Unit
    }
}

private fun drawRoute(style: Style, route: Route?) {
    var source = style.getSourceAs<GeoJsonSource>("route")
    if (source == null) {
        source = GeoJsonSource("route")
        style.addSource(source)
        fun line(id: String, color: String, width: Float, strength: Float, soft: Float) =
            LineLayer(id, "route").withProperties(
                lineColor(color), lineWidth(width), lineOpacity(strength), lineBlur(soft),
                lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
            )
        val layers = listOf(line("route-glow", "#00B8E6", 26f, 0.45f, 16f), line("route", "#00E5FF", 9f, 1f, 0f))
        // Under the first text layer, so road names stay readable on top of the route.
        val labels = style.layers.firstOrNull { it is SymbolLayer && it.sourceLayer == "transportation_name" }
        layers.forEach { if (labels != null) style.addLayerBelow(it, labels.id) else style.addLayer(it) }
    }
    if (route == null) source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
    else source.setGeoJson(LineString.fromLngLats(route.points.map { GeoPoint.fromLngLat(it.lng, it.lat) }))
}

/** How far down the panel the rider is: more of the road ahead stays in view. */
private const val RIDER_AT = 0.62f

@Composable
fun MapPane(modifier: Modifier, full: Boolean, below: Dp, onAllow: () -> Unit, onReady: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var following by remember { mutableStateOf(true) }
    var positioned by remember { mutableStateOf(false) }
    var zoomBy by remember { mutableDoubleStateOf(0.0) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var shown by remember { mutableStateOf<CameraPosition?>(null) }

    val view = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            getMapAsync { ready ->
                ready.uiSettings.apply {
                    isCompassEnabled = false
                    // The credit is written on the panel, where the cards do not cover it.
                    isLogoEnabled = false
                    isAttributionEnabled = false
                }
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

    // Again when the internet comes back, if the map could not load without it.
    val online = SystemStatus.online
    LaunchedEffect(map, online) {
        if (style == null) map?.setStyle(STYLE) {
            paint(it)
            style = it
        }
    }

    val here = Drive.location
    val route = Nav.route
    LaunchedEffect(style, route) { style?.let { drawRoute(it, route) } }

    // Show the whole route once, before the trip starts.
    val previewing = Nav.phase == Nav.Phase.Preview && route != null
    LaunchedEffect(map, previewing, route, size) {
        if (previewing && size.height > 0) {
            val bounds = LatLngBounds.Builder().includes(route.points.map { LatLng(it.lat, it.lng) }).build()
            map?.easeCamera(CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, size.width / 9, size.height * 3 / 10, size.width / 9, size.height / 4), 800)
            shown = null
        } else following = true
    }

    LaunchedEffect(map, here, following, previewing, zoomBy, size) {
        val target = map ?: return@LaunchedEffect
        if (here == null || !following || previewing || size.height == 0) return@LaunchedEffect
        val driving = Nav.phase == Nav.Phase.Driving
        val heading = if (here.hasBearing() && Drive.speedKmh > 5) here.bearing.toDouble()
            else target.cameraPosition.bearing
        val next = CameraPosition.Builder().target(LatLng(here.latitude, here.longitude))
            .zoom((if (driving) 16.5 else 15.5) + zoomBy).tilt(45.0).bearing(heading)
            // Also clears the padding that the route preview leaves behind.
            .padding(0.0, size.height * (2.0 * RIDER_AT - 1), 0.0, 0.0).build()
        // A parked bike needs no new picture every second.
        if (shown?.isLike(next) == true) return@LaunchedEffect
        shown = next
        val update = CameraUpdateFactory.newCameraPosition(next)
        // Glide for as long as the gap between GPS fixes, so movement looks continuous.
        if (positioned) target.easeCamera(update, 1000, false) else target.moveCamera(update)
        positioned = true
    }
    // After a look around, the camera has to come back even to the same place.
    LaunchedEffect(following) { if (!following) shown = null }

    Box(modifier.onSizeChanged { size = it }) {
        AndroidView({ view }, Modifier.fillMaxSize())
        RoundCorners(below)
        val gps = Drive.gps
        if (here == null) MapMessage(gps, onAllow)
        else if (following && !previewing) RiderMark(
            Modifier.align(BiasAlignment(0f, 2 * RIDER_AT - 1)), gps == Drive.Gps.Live
        )
        if (style == null && !online) DeckText(
            "The map needs internet", 27, Modifier.align(BiasAlignment(0f, -0.3f)), Deck.Warning
        )
        Column(
            Modifier.align(if (full) Alignment.CenterEnd else BiasAlignment(1f, 0.25f)).padding(end = 14.u),
            Arrangement.spacedBy(12.u)
        ) {
            if (full && !previewing) {
                MapButton("+", "Zoom in") { zoomBy = (zoomBy + 1).coerceAtMost(3.0) }
                MapButton("−", "Zoom out") { zoomBy = (zoomBy - 1).coerceAtLeast(-6.0) }
            }
            if (here != null && !following && !previewing) MapButton(null, "Back to my position") { following = true }
        }
        Text(
            "© OpenFreeMap © OpenMapTiles © OpenStreetMap".let { if (full) it else "© OpenStreetMap" },
            Modifier.align(if (full) Alignment.BottomEnd else BiasAlignment(1f, if (Nav.phase == Nav.Phase.Idle) 1f else 0.6f))
                .padding(end = 16.u, bottom = 8.u).background(Deck.Night.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
            Deck.TextSoft, fontSize = 9.sp
        )
    }
}

private fun CameraPosition.isLike(other: CameraPosition): Boolean {
    val from = target ?: return false
    val to = other.target ?: return false
    return from.distanceTo(to) < 1.0 && abs(bearing - other.bearing) < 1 && zoom == other.zoom &&
        padding.contentEquals(other.padding)
}

/** [below] is the distance to the lower edge of the screen. The map is a surface of its own behind the window and cannot be clipped, so its corners are painted over. */
@Composable
private fun RoundCorners(below: Dp) {
    val radius = 38.u
    val foot = FOOT.u
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val corners = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius.toPx())))
        }
        // The same light as the background has here, or the lower corners would show.
        val end = size.height + below.toPx()
        val night = Brush.verticalGradient(listOf(Deck.Night, Deck.Foot), end - foot.toPx(), end)
        onDrawBehind { drawPath(corners, night) }
    }.deckPanel(radius, filled = false))
}

@Composable
private fun BoxScope.MapMessage(gps: Drive.Gps, onAllow: () -> Unit) {
    val context = LocalContext.current
    val (text, action) = when (gps) {
        Drive.Gps.NotAllowed -> "Location is not allowed" to "Allow"
        Drive.Gps.Off -> "Location is off" to "Turn on"
        else -> "Waiting for GPS" to null
    }
    Column(
        Modifier.align(BiasAlignment(0f, 0.2f)).background(Deck.SurfaceLow, RoundedCornerShape(26.u)).padding(24.u),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DeckText(text, 30)
        if (action != null) BigButton(action, Modifier.padding(top = 10.u).height(DeckLayout.TOUCH.dp)) {
            if (gps == Drive.Gps.NotAllowed) onAllow()
            else context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }
}

/** The arrow of the design. Grey while the position is an old one. */
@Composable
private fun RiderMark(modifier: Modifier, live: Boolean) {
    Spacer(modifier.size(104.u).drawWithCache {
        val s = size.minDimension
        fun arrow(inset: Float) = Path().apply {
            moveTo(s / 2, s * (0.1f + inset))
            lineTo(s * (0.94f - inset), s * (0.86f - inset * 0.5f))
            lineTo(s / 2, s * (0.68f - inset * 0.2f))
            lineTo(s * (0.06f + inset), s * (0.86f - inset * 0.5f))
            close()
        }
        val round = PathEffect.cornerPathEffect(s * 0.07f)
        val body = arrow(0.04f)
        val inner = arrow(0.19f)
        val color = if (live) Color(0xFF1597F5) else Deck.Off
        onDrawBehind {
            drawPath(body, if (live) Deck.Cyan else Deck.Off, 0.25f, Stroke(s * 0.2f, pathEffect = round))
            drawPath(body, Brush.verticalGradient(listOf(if (live) Deck.Cyan else Deck.Off, color)))
            drawPath(body, Color.White, style = Stroke(s * 0.045f, pathEffect = round))
            drawPath(inner, Color.White)
        }
    }.semantics { contentDescription = if (live) "Your position" else "Your last position" })
}

@Composable
private fun MapButton(text: String?, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.u)
    Box(
        Modifier.size(DeckLayout.TOUCH.dp).clip(shape).background(Deck.SurfaceLow).border(1.dp, Deck.Edge, shape)
            .clickable(onClickLabel = label, onClick = onClick), Alignment.Center
    ) {
        if (text != null) DeckText(text, 52, Modifier.semantics { contentDescription = label })
        else Icon(painterResource(R.drawable.os_ic_map), label, Modifier.size(28.dp), Deck.Cyan)
    }
}
