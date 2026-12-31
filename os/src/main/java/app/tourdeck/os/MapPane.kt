package app.tourdeck.os

import android.animation.ValueAnimator
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.location.Location
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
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
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.lineBlur
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Geometry
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point as GeoPoint
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull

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

internal fun List<Point>.toLine() = LineString.fromLngLats(map { GeoPoint.fromLngLat(it.lng, it.lat) })

/** Adds what TOUR DECK draws on the map: the routes, the destination and the rider. Empty until they are known. */
private fun prepare(style: Style, flag: Bitmap) {
    listOf(OTHERS, ROUTE_DONE, ROUTE_AHEAD, TARGET, RIDER).forEach { style.addSource(GeoJsonSource(it)) }
    // The library then knows how far along the line each place of it is.
    style.addSource(GeoJsonSource(ROUTE, GeoJsonOptions().withLineMetrics(true)))
    fun line(id: String, source: String, color: String, width: Float, strength: Float, soft: Float, ends: String = Property.LINE_CAP_ROUND) =
        LineLayer(id, source).withProperties(
            lineColor(color), lineWidth(width), lineOpacity(strength), lineBlur(soft),
            lineCap(ends), lineJoin(Property.LINE_JOIN_ROUND)
        )
    // Under the first text layer, so road names stay readable on top of the route.
    val labels = style.layers.firstOrNull { it is SymbolLayer && it.sourceLayer == "transportation_name" }
    // Flat ends, so that two stretches meet without a brighter spot. Only a clear line can have round ones there.
    fun glow(id: String, source: String) = line(id, source, DeckArt.ROUTE_GLOW, 26f, 0.45f, 16f, Property.LINE_CAP_BUTT)
    listOf(
        line("others", OTHERS, DeckArt.OTHER_ROUTE, 7f, 0.7f, 0f),
        line("route-done", ROUTE_DONE, DeckArt.ROUTE_DONE, 9f, 1f, 0f),
        glow("route-ahead-glow", ROUTE_AHEAD), glow("route-glow", ROUTE),
        line("route-ahead", ROUTE_AHEAD, DeckArt.ROUTE, 9f, 1f, 0f), line("route", ROUTE, DeckArt.ROUTE, 9f, 1f, 0f)
    ).forEach { if (labels != null) style.addLayerBelow(it, labels.id) else style.addLayer(it) }
    style.addImage("flag", flag)
    // A white ring with a flag. The rider is an arrow or a blue dot, so the two are never mixed up.
    style.addLayer(CircleLayer("target-ring", TARGET).withProperties(
        circleRadius(17f), circleColor(DeckArt.LAND), circleStrokeColor(DeckArt.MARK), circleStrokeWidth(3f)
    ))
    style.addLayer(SymbolLayer("target", TARGET).withProperties(iconImage("flag"), iconAllowOverlap(true), iconIgnorePlacement(true)))
    style.addLayer(CircleLayer("rider", RIDER).withProperties(
        circleRadius(9f), circleStrokeColor(DeckArt.MARK), circleStrokeWidth(3f)
    ))
}

internal fun Style.fill(source: String, shape: Geometry?) {
    val to = getSourceAs<GeoJsonSource>(source) ?: return
    if (shape == null) to.setGeoJson(FeatureCollection.fromFeatures(emptyList())) else to.setGeoJson(shape)
}

private const val OTHERS = "other-routes"
/** The stretch around the rider, and what lies before and after it. See [RouteTrail]. */
internal const val ROUTE = "route"
internal const val ROUTE_DONE = "route-done"
internal const val ROUTE_AHEAD = "route-ahead"
private const val TARGET = "destination"
private const val RIDER = "rider"

internal enum class MapNote { None, Position, SignalLost, NeedsInternet, PartsMissing, Failed, Loading }

/** One note at a time, the one that matters most to the rider. [known] means that there is a position, maybe an old one. */
internal fun mapNote(gps: Drive.Gps, known: Boolean, driving: Boolean, online: Boolean, loaded: Boolean, failed: Boolean) = when {
    // Guidance says by itself that GPS is gone, but not how to switch it on.
    !known || gps == Drive.Gps.NotAllowed || gps == Drive.Gps.Off -> MapNote.Position
    (gps == Drive.Gps.Lost || gps == Drive.Gps.Weak) && !driving -> MapNote.SignalLost
    !online -> if (loaded) MapNote.PartsMissing else MapNote.NeedsInternet
    loaded -> MapNote.None
    failed -> MapNote.Failed
    else -> MapNote.Loading
}

/** More of the road ahead at speed. Each step waits a little on the way back, so the map does not pump. */
internal fun ridingZoom(kmh: Int, before: Double): Double = when {
    kmh >= 90 || (before == FAST && kmh > 80) -> FAST
    kmh >= 50 || (before <= MIDDLE && kmh > 40) -> MIDDLE
    else -> SLOW
}

private const val SLOW = 16.5
private const val MIDDLE = 15.75
private const val FAST = 15.0

/** How far down the panel the rider is: more of the road ahead stays in view. */
private const val RIDER_AT = 0.62f

/** Whether the phone is short of memory. That the app was only hidden is no reason to forget the map. */
@Suppress("DEPRECATION")
internal fun isTight(level: Int) =
    level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN

/** How often a map that nobody sees moves on. The places around the rider stay loaded, so returning to it is instant. */
internal const val COVERED_MS = 10_000L

/**
 * Where the map is to show the rider: every fix, or now and then while a page is [covered] by another one. Who reads it
 * while composing is composed again with every fix.
 */
@Composable
internal fun placeForMap(covered: Boolean): State<Location?> {
    val here = remember { mutableStateOf(Drive.location) }
    LaunchedEffect(covered) {
        snapshotFlow { Drive.location }.collect {
            here.value = it
            if (covered) delay(COVERED_MS)
        }
    }
    return here
}

/** [covered]: another page lies over the map. */
@Composable
fun MapPane(
    modifier: Modifier, full: Boolean, covered: Boolean, place: DeckPlace, onAllow: () -> Unit, onReady: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var following by remember { mutableStateOf(true) }
    var positioned by remember { mutableStateOf(false) }
    var zoomBy by remember { mutableDoubleStateOf(0.0) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var shown by remember { mutableStateOf<CameraPosition?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var riding by remember { mutableDoubleStateOf(SLOW) }
    val north = DeckSettings.mapUp.value == MapUp.North
    // Only a map that turns has the road ahead above the rider.
    val riderAt = if (north) 0.5f else RIDER_AT
    /** Where the rider last moved to. Only for a map that does not turn; the other one is turned that way itself. */
    var course by remember { mutableFloatStateOf(0f) }

    val view = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            addOnDidFailLoadingMapListener { failed = true }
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
        // Drops the parts of the map that are not in view. They come back from the storage of the phone.
        val pressure = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) { if (isTight(level)) view.onLowMemory() }
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = view.onLowMemory()
            override fun onConfigurationChanged(new: Configuration) = Unit
        }
        val app = context.applicationContext
        app.registerComponentCallbacks(pressure)
        onDispose {
            app.unregisterComponentCallbacks(pressure)
            lifecycle.removeObserver(observer)
            view.onDestroy()
        }
    }

    // Again when the internet comes back, if the map could not load without it.
    val online = SystemStatus.online
    LaunchedEffect(map, online, attempt) {
        if (style != null) return@LaunchedEffect
        failed = false
        map?.setStyle(STYLE) {
            paint(it)
            prepare(it, ContextCompat.getDrawable(context, R.drawable.os_ic_flag)!!.apply { setTint(android.graphics.Color.WHITE) }
                .toBitmap((20 * density).toInt(), (20 * density).toInt()))
            style = it
        }
    }

    val here = placeForMap(covered)
    // The panel only asks whether there is a place. The camera follows it below, so a new one redraws nothing around the map.
    val known by remember { derivedStateOf { here.value != null } }
    val gps = Drive.gps
    val route = Nav.route
    val routes = Nav.routes
    val target = Nav.place
    val hidden = rememberUpdatedState(covered)
    LaunchedEffect(style, route) {
        val on = style ?: return@LaunchedEffect
        if (route == null) return@LaunchedEffect RouteTrail.clear(on)
        val trail = RouteTrail(on, route)
        trail.show(Nav.passed, false)
        // Nobody sees a covered map fade. Back in view the camera jumps, and so does the fade.
        var seen = false
        snapshotFlow { if (hidden.value) null else Nav.passed }.collect {
            if (it != null) trail.show(it, seen && glides())
            seen = it != null
        }
    }
    LaunchedEffect(style, route, routes) {
        style?.fill(OTHERS, (routes - setOfNotNull(route)).takeIf { it.isNotEmpty() }
            ?.let { MultiLineString.fromLineStrings(it.map { other -> other.points.toLine() }) })
    }
    LaunchedEffect(style, target) { style?.fill(TARGET, target?.point?.let { GeoPoint.fromLngLat(it.lng, it.lat) }) }

    // Show the whole route once, before the trip starts.
    val previewing = Nav.phase == Nav.Phase.Preview && route != null
    // On the wide page the cards take the left side, so the route goes beside them. Elsewhere between them.
    val cards = if (full) with(LocalDensity.current) { (760.u + DeckSpace.L.u * 2).roundToPx() } else 0
    LaunchedEffect(map, previewing, route, size, cards) {
        if (previewing && size.height > 0) {
            val bounds = LatLngBounds.Builder().includes(route.points.map { LatLng(it.lat, it.lng) }).build()
            val beside = cards > 0 && size.width > cards * 1.6
            val (left, top, bottom) = if (beside) Triple(cards + size.width / 20, size.height / 8, size.height / 6)
                else Triple(size.width / 9, size.height * 3 / 10, size.height / 4)
            val all = CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, left, top, size.width / 9, bottom)
            if (glides()) map?.easeCamera(all, 800) else map?.moveCamera(all)
            shown = null
        } else following = true
    }

    // The arrow stands still on the screen while the map follows. At any other time the rider is a dot on the map.
    val dot = known && (!following || previewing)
    val dotAt = if (dot) here.value else null
    val live = gps == Drive.Gps.Live
    // Every change here makes the map draw about 25 pictures, also when it looks the same as before.
    LaunchedEffect(style, live) { style?.getLayer(RIDER)?.setProperties(circleColor(if (live) DeckArt.RIDER else DeckArt.RIDER_OLD)) }
    LaunchedEffect(style, dotAt?.latitude, dotAt?.longitude) {
        style?.fill(RIDER, dotAt?.let { GeoPoint.fromLngLat(it.longitude, it.latitude) })
    }

    LaunchedEffect(map, covered, following, previewing, zoomBy, size, north) {
        val target = map ?: return@LaunchedEffect
        if (!following || previewing || size.height == 0) return@LaunchedEffect
        snapshotFlow { here.value }.filterNotNull().collect { fix ->
            val driving = Nav.phase == Nav.Phase.Driving
            val moves = fix.hasBearing() && Drive.speedKmh > 5
            if (moves) course = fix.bearing
            val heading = if (north) 0.0 else if (moves) fix.bearing.toDouble() else target.cameraPosition.bearing
            if (driving) riding = ridingZoom(Drive.speedKmh, riding)
            val next = CameraPosition.Builder().target(LatLng(fix.latitude, fix.longitude))
                .zoom((if (driving) riding else 15.5) + zoomBy).tilt(if (north) 0.0 else 45.0).bearing(heading)
                // Also clears the padding that the route preview leaves behind.
                .padding(0.0, size.height * (2.0 * riderAt - 1), 0.0, 0.0).build()
            // A parked bike needs no new picture every second.
            if (shown?.isLike(next) == true) return@collect
            shown = next
            val update = CameraUpdateFactory.newCameraPosition(next)
            // Glide for as long as the gap between GPS fixes, so movement looks continuous.
            if (positioned && glides()) target.easeCamera(update, 1000, false) else target.moveCamera(update)
            // Nobody sees a covered map glide, and back in view it begins at the right place.
            positioned = !covered
        }
    }
    // After a look around, the camera has to come back even to the same place.
    LaunchedEffect(following) { if (!following) shown = null }

    Box(modifier.onSizeChanged { size = it }) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Spacer(Modifier.fillMaxSize().deckCorners(place))
        if (known && !dot) RiderMark(
            Modifier.align(BiasAlignment(0f, 2 * riderAt - 1)).rotate(if (north) course else 0f), gps == Drive.Gps.Live
        )
        val spot = Modifier.align(BiasAlignment(0f, NOTE_AT))
        when (mapNote(gps, known, Nav.phase == Nav.Phase.Driving, online, style != null, failed)) {
            MapNote.None -> Unit
            MapNote.Position -> MapMessage(gps, if (!known) BiasAlignment(0f, 0.2f) else BiasAlignment(if (full) 0.6f else 0f, NOTE_AT), onAllow)
            MapNote.SignalLost -> DeckBadge(
                "GPS signal ${if (gps == Drive.Gps.Weak) "is weak" else "lost"}. This is your last position.", DeckTone.Warning, spot
            )
            MapNote.NeedsInternet -> DeckBadge("The map needs internet", DeckTone.Warning, spot)
            MapNote.PartsMissing -> DeckBadge("No internet. Parts of the map may be missing.", DeckTone.Warning, spot)
            MapNote.Failed -> DeckMessage(
                "The map could not load", spot.background(Deck.SurfaceLow, deckShape(DeckRadius.CONTROL)),
                tone = DeckTone.Warning, action = "Try again"
            ) { attempt++ }
            MapNote.Loading -> DeckBadge("Loading the map", modifier = spot)
        }
        Column(
            Modifier.align(if (full) Alignment.CenterEnd else BiasAlignment(1f, 0.25f)).padding(end = DeckSpace.S.u),
            Arrangement.spacedBy(DeckSpace.S.u)
        ) {
            if (full && !previewing) {
                MapButton(R.drawable.os_ic_new, "Zoom in") {
                    if (following) zoomBy = (zoomBy + 1).coerceAtMost(3.0) else map?.easeCamera(CameraUpdateFactory.zoomIn())
                }
                MapButton(R.drawable.os_ic_less, "Zoom out") {
                    if (following) zoomBy = (zoomBy - 1).coerceAtLeast(-6.0) else map?.easeCamera(CameraUpdateFactory.zoomOut())
                }
            }
            if (known && !following && !previewing) MapButton(R.drawable.os_ic_map, "Back to my position") { following = true }
        }
        // The licences of the map and of the routes ask for this line.
        DeckText(
            when {
                !full -> if (route == null) "© OpenStreetMap" else "© OpenStreetMap  •  ${route.provider}"
                route == null -> MAP_CREDIT
                // Two lines, or the cards would cover the beginning.
                else -> "$MAP_CREDIT\nRoute: ${route.provider}, times without live traffic"
            }, CREDIT,
            Modifier.align(if (full) Alignment.BottomEnd else BiasAlignment(1f, if (Nav.phase == Nav.Phase.Idle) 1f else 0.6f))
                .padding(end = DeckSpace.M.u, bottom = DeckSpace.XS.u)
                .background(Deck.Night.copy(alpha = 0.6f), deckShape(DeckSpace.XS)).padding(horizontal = 4.dp),
            lines = 2, align = TextAlign.End
        )
    }
}

/** Between the card at the top and the rider. */
private const val NOTE_AT = -0.25f

private const val MAP_CREDIT = "© OpenFreeMap © OpenMapTiles © OpenStreetMap"
private val CREDIT = DeckStyle(18, color = Deck.TextSoft)

private fun glides() = ValueAnimator.areAnimatorsEnabled() && !DeckSettings.reduceMotion.value

private fun CameraPosition.isLike(other: CameraPosition): Boolean {
    val from = target ?: return false
    val to = other.target ?: return false
    return from.distanceTo(to) < 1.0 && abs(bearing - other.bearing) < 1 && zoom == other.zoom && tilt == other.tilt &&
        padding.contentEquals(other.padding)
}

@Composable
private fun BoxScope.MapMessage(gps: Drive.Gps, at: Alignment, onAllow: () -> Unit) {
    val context = LocalContext.current
    val (text, action) = when (gps) {
        Drive.Gps.NotAllowed -> "Location is not allowed" to "Allow"
        Drive.Gps.Off -> "Location is off" to "Turn on"
        else -> "Waiting for GPS" to null
    }
    DeckMessage(
        text, Modifier.align(at).background(Deck.SurfaceLow, deckShape(DeckRadius.CONTROL)),
        icon = R.drawable.os_ic_pin, tone = if (action == null) DeckTone.Neutral else DeckTone.Warning,
        loading = action == null, action = action
    ) {
        if (gps == Drive.Gps.NotAllowed) onAllow()
        else context.tryOpen(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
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
