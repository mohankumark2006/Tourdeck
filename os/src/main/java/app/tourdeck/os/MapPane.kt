package app.tourdeck.os

import android.animation.ValueAnimator
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.tourdeck.os.design.*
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
        is BackgroundLayer -> layer.setProperties(backgroundColor(DeckArt.LAND))
        is FillLayer -> layer.setProperties(
            fillColor(
                when {
                    id == "water" -> DeckArt.WATER
                    id == "building" -> DeckArt.BUILDING
                    "wood" in id || "park" in id -> DeckArt.PARK
                    else -> DeckArt.GROUND
                }
            )
        )
        is LineLayer -> layer.setProperties(
            lineColor(
                when {
                    "casing" in id || "dashline" in id -> DeckArt.ROAD_EDGE
                    "motorway" in id -> DeckArt.MOTORWAY
                    "major" in id -> DeckArt.MAIN_ROAD
                    "minor" in id && "highway" in id -> DeckArt.STREET
                    "waterway" in id -> DeckArt.WATER
                    "boundary" in id -> DeckArt.BORDER
                    else -> DeckArt.PATH
                }
            )
        )
        is SymbolLayer -> layer.setProperties(textColor(DeckArt.PLACE), textHaloColor(DeckArt.LAND))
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
        val layers = listOf(line("route-glow", DeckArt.ROUTE_GLOW, 26f, 0.45f, 16f), line("route", DeckArt.ROUTE, 9f, 1f, 0f))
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
fun MapPane(modifier: Modifier, full: Boolean, place: DeckPlace, onAllow: () -> Unit, onReady: () -> Unit) {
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
        if (positioned && ValueAnimator.areAnimatorsEnabled()) target.easeCamera(update, 1000, false) else target.moveCamera(update)
        positioned = true
    }
    // After a look around, the camera has to come back even to the same place.
    LaunchedEffect(following) { if (!following) shown = null }

    Box(modifier.onSizeChanged { size = it }) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Spacer(Modifier.fillMaxSize().deckCorners(place))
        val gps = Drive.gps
        if (here == null) MapMessage(gps, onAllow)
        else if (following && !previewing) RiderMark(
            Modifier.align(BiasAlignment(0f, 2 * RIDER_AT - 1)), gps == Drive.Gps.Live
        )
        if (style == null && !online) DeckBadge(
            "The map needs internet", DeckTone.Warning, Modifier.align(BiasAlignment(0f, -0.3f))
        )
        Column(
            Modifier.align(if (full) Alignment.CenterEnd else BiasAlignment(1f, 0.25f)).padding(end = DeckSpace.S.u),
            Arrangement.spacedBy(DeckSpace.S.u)
        ) {
            if (full && !previewing) {
                MapButton(R.drawable.os_ic_new, "Zoom in") { zoomBy = (zoomBy + 1).coerceAtMost(3.0) }
                MapButton(R.drawable.os_ic_less, "Zoom out") { zoomBy = (zoomBy - 1).coerceAtLeast(-6.0) }
            }
            if (here != null && !following && !previewing) MapButton(R.drawable.os_ic_map, "Back to my position") { following = true }
        }
        // The licence of the map asks for this line.
        DeckText(
            if (full) "© OpenFreeMap © OpenMapTiles © OpenStreetMap" else "© OpenStreetMap", CREDIT,
            Modifier.align(if (full) Alignment.BottomEnd else BiasAlignment(1f, if (Nav.phase == Nav.Phase.Idle) 1f else 0.6f))
                .padding(end = DeckSpace.M.u, bottom = DeckSpace.XS.u)
                .background(Deck.Night.copy(alpha = 0.6f), deckShape(DeckSpace.XS)).padding(horizontal = 4.dp)
        )
    }
}

private val CREDIT = DeckStyle(18, color = Deck.TextSoft)

private fun CameraPosition.isLike(other: CameraPosition): Boolean {
    val from = target ?: return false
    val to = other.target ?: return false
    return from.distanceTo(to) < 1.0 && abs(bearing - other.bearing) < 1 && zoom == other.zoom &&
        padding.contentEquals(other.padding)
}

@Composable
private fun BoxScope.MapMessage(gps: Drive.Gps, onAllow: () -> Unit) {
    val context = LocalContext.current
    val (text, action) = when (gps) {
        Drive.Gps.NotAllowed -> "Location is not allowed" to "Allow"
        Drive.Gps.Off -> "Location is off" to "Turn on"
        else -> "Waiting for GPS" to null
    }
    DeckMessage(
        text, Modifier.align(BiasAlignment(0f, 0.2f)).background(Deck.SurfaceLow, deckShape(DeckRadius.CONTROL)),
        icon = R.drawable.os_ic_pin, tone = if (action == null) DeckTone.Neutral else DeckTone.Warning,
        loading = action == null, action = action
    ) {
        if (gps == Drive.Gps.NotAllowed) onAllow()
        else context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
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
        val color = if (live) DeckArt.Rider else Deck.Off
        onDrawBehind {
            drawPath(body, if (live) Deck.Cyan else Deck.Off, 0.25f, Stroke(s * 0.2f, pathEffect = round))
            drawPath(body, Brush.verticalGradient(listOf(if (live) Deck.Cyan else Deck.Off, color)))
            drawPath(body, Deck.Text, style = Stroke(s * 0.045f, pathEffect = round))
            drawPath(inner, Deck.Text)
        }
    }.semantics { contentDescription = if (live) "Your position" else "Your last position" })
}

@Composable
private fun MapButton(icon: Int, label: String, onTap: () -> Unit) = DeckIconButton(
    icon, label, kind = DeckIconKind.Raised, iconSize = 28.dp, color = Deck.Cyan, onTap = onTap
)
