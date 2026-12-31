package app.tourdeck.os

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import org.maplibre.android.LibraryLoader
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.OnMapReadyCallback
import org.maplibre.android.maps.Style
import org.maplibre.android.maps.UiSettings
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.Source
import org.maplibre.android.utils.ThreadUtils
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Geometry
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewGroup

/**
 * The map library without its native half, which only runs on a phone. It draws nothing and writes down what it is told, so
 * the real MapPane can be tested: how often it speaks to the map, and what it says. Whether the library then draws the
 * right thing is not tested here.
 */
internal object MapLog {
    /** [ms] is null for a jump. [whole] shows a whole route instead of the rider. */
    class Move(val to: CameraPosition, val ms: Int?, val whole: Boolean)

    val moves = mutableListOf<Move>()
    /** What a source was given, by its name. */
    val shapes = mutableListOf<Pair<String, Any?>>()
    /** Layers that got a new look after the style was made. */
    val looks = mutableListOf<String>()
    /** Where on the stretch around the rider the fade of the route begins and ends, as often as it was told. */
    val fades = mutableListOf<Pair<Float, Float>>()
    val views = mutableListOf<FakeMapView>()
    var styles = 0
    /** The internet answers with a map. */
    var loads = true
    val view get() = views.last()

    /** Everything after which the map library draws again. */
    val drawn get() = moves.size + shapes.size + looks.size

    fun quiet() { moves.clear(); shapes.clear(); looks.clear(); fades.clear(); styles = 0 }

    fun clear() { quiet(); views.clear(); loads = true }

    /** Give these to @Config, together with [PACKAGE] as an instrumented package. */
    const val PACKAGE = "org.maplibre.android"
}

@Implements(LibraryLoader::class)
class FakeLoader {
    companion object {
        @JvmStatic @Implementation fun load() = Unit
    }
}

@Implements(MapLibre::class)
class FakeMapLibre {
    companion object {
        @JvmStatic @Implementation fun getInstance(context: Context): MapLibre? = null
    }
}

/** The library insists on the main thread, and first wants to be started for that. */
@Implements(ThreadUtils::class)
class FakeThreads {
    companion object {
        @JvmStatic @Implementation fun checkThread(where: String) = Unit
    }
}

@Implements(MapView::class, callThroughByDefault = false)
class FakeMapView : ShadowViewGroup() {
    val steps = mutableListOf<String>()
    val map: MapLibreMap = Shadow.newInstanceOf(MapLibreMap::class.java)
    private var onFail: MapView.OnDidFailLoadingMapListener? = null

    init { MapLog.views += this }

    @Implementation fun initialize(context: Context, options: MapLibreMapOptions) = Unit
    @Implementation fun onCreate(saved: Bundle?) { steps += "create" }
    @Implementation fun onStart() { steps += "start" }
    @Implementation fun onResume() { steps += "resume" }
    @Implementation fun onPause() { steps += "pause" }
    @Implementation fun onStop() { steps += "stop" }
    @Implementation fun onDestroy() { steps += "destroy" }
    @Implementation fun onLowMemory() { steps += "low memory" }
    @Implementation fun getMapAsync(ready: OnMapReadyCallback) = ready.onMapReady(map)
    @Implementation fun addOnDidFailLoadingMapListener(listener: MapView.OnDidFailLoadingMapListener) { onFail = listener }

    fun fail() = onFail!!.onDidFailLoadingMap("test")
    /** A finger takes the map. */
    fun drag() = Shadow.extract<FakeMap>(map).drag()
}

@Implements(MapLibreMap::class, callThroughByDefault = false)
class FakeMap {
    @RealObject private lateinit var real: MapLibreMap
    private var at = CameraPosition.Builder().target(LatLng(0.0, 0.0)).zoom(0.0).build()
    private val onMove = mutableListOf<MapLibreMap.OnCameraMoveStartedListener>()
    private var whole = false

    fun drag() = onMove.forEach { it.onCameraMoveStarted(MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) }

    private fun go(update: CameraUpdate, ms: Int?) {
        whole = false
        val to = update.getCameraPosition(real) ?: at
        MapLog.moves += MapLog.Move(to, ms, whole)
        at = to
    }

    @Implementation fun getUiSettings(): UiSettings = Shadow.newInstanceOf(UiSettings::class.java)
    @Implementation fun getCameraPosition() = at
    @Implementation fun setCameraPosition(to: CameraPosition) { at = to }
    @Implementation fun moveCamera(update: CameraUpdate) = go(update, null)
    @Implementation fun easeCamera(update: CameraUpdate) = go(update, 300)
    @Implementation fun easeCamera(update: CameraUpdate, ms: Int) = go(update, ms)
    @Implementation fun easeCamera(update: CameraUpdate, ms: Int, interpolate: Boolean) = go(update, ms)
    @Implementation fun addOnCameraMoveStartedListener(listener: MapLibreMap.OnCameraMoveStartedListener) { onMove += listener }

    @Implementation
    fun getCameraForLatLngBounds(bounds: LatLngBounds, padding: IntArray, bearing: Double, tilt: Double): CameraPosition {
        whole = true
        return CameraPosition.Builder().target(bounds.center).zoom(12.0).bearing(bearing).tilt(tilt).build()
    }

    @Implementation fun setStyle(url: String, loaded: Style.OnStyleLoaded) {
        MapLog.styles++
        // Never at once: the real one comes over the internet.
        if (MapLog.loads) Handler(Looper.getMainLooper()).postDelayed({ loaded.onStyleLoaded(Shadow.newInstanceOf(Style::class.java)) }, 50)
    }
}

@Implements(UiSettings::class, callThroughByDefault = false)
class FakeUiSettings

@Implements(Style::class, callThroughByDefault = false)
class FakeStyle {
    private val sources = mutableMapOf<String, Source>()
    private val all = mutableListOf<Layer>()

    @Implementation fun getLayers(): List<Layer> = all.toList()
    @Implementation fun getLayer(id: String): Layer? = all.firstOrNull { it.id == id }
    @Implementation fun addLayer(layer: Layer) { all += layer }
    @Implementation fun addLayerBelow(layer: Layer, below: String) { all += layer }
    @Implementation fun addSource(source: Source) { sources[source.id] = source }
    @Implementation fun getSourceAs(id: String): Source? = sources[id]
    @Implementation fun addImage(name: String, picture: Bitmap) = Unit
}

@Implements(Source::class, callThroughByDefault = false)
open class FakeAnySource {
    protected var name = ""
    @Implementation fun getId() = name
}

@Implements(GeoJsonSource::class, callThroughByDefault = false)
class FakeSource : FakeAnySource() {
    @Implementation fun __constructor__(id: String) { name = id }
    @Implementation fun __constructor__(id: String, options: GeoJsonOptions) { name = id }
    @Implementation fun setGeoJson(shape: Geometry?) { MapLog.shapes += name to shape }
    @Implementation fun setGeoJson(shape: FeatureCollection?) { MapLog.shapes += name to null }
}

@Implements(Layer::class, callThroughByDefault = false)
open class FakeLayer {
    protected var name = ""
    /** The looks it begins with come before it belongs to a map. */
    private var made = false

    @Implementation fun getId() = name
    @Implementation fun setProperties(vararg looks: PropertyValue<*>) {
        if (made) MapLog.looks += name
        // ["interpolate", ["linear"], ["line-progress"], begin, colour, end, colour]
        if (name == "route") looks.firstOrNull { it.name == "line-gradient" }?.let {
            val said = (it.value as Expression).toArray()
            MapLog.fades += (said[3] as Number).toFloat() to (said[5] as Number).toFloat()
        }
        made = true
    }
}

@Implements(LineLayer::class, callThroughByDefault = false)
class FakeLineLayer : FakeLayer() {
    @RealObject private lateinit var real: LineLayer
    @Implementation fun __constructor__(id: String, source: String) { name = id }
    @Implementation fun withProperties(vararg looks: PropertyValue<*>): LineLayer { setProperties(*looks); return real }
}

@Implements(CircleLayer::class, callThroughByDefault = false)
class FakeCircleLayer : FakeLayer() {
    @RealObject private lateinit var real: CircleLayer
    @Implementation fun __constructor__(id: String, source: String) { name = id }
    @Implementation fun withProperties(vararg looks: PropertyValue<*>): CircleLayer { setProperties(*looks); return real }
}

@Implements(SymbolLayer::class, callThroughByDefault = false)
class FakeSymbolLayer : FakeLayer() {
    @RealObject private lateinit var real: SymbolLayer
    @Implementation fun __constructor__(id: String, source: String) { name = id }
    @Implementation fun withProperties(vararg looks: PropertyValue<*>): SymbolLayer { setProperties(*looks); return real }
}
