package app.tourdeck.os

import android.Manifest
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.DeckPlace
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The real map panel, with a map library that writes down what it is told. Everything it is told costs the phone a picture. */
@Config(
    instrumentedPackages = [MapLog.PACKAGE],
    shadows = [FakeLoader::class, FakeThreads::class, FakeMapLibre::class, FakeMapView::class, FakeMap::class, FakeUiSettings::class, FakeStyle::class,
        FakeAnySource::class, FakeSource::class, FakeLayer::class, FakeLineLayer::class, FakeCircleLayer::class, FakeSymbolLayer::class]
)
class MapCameraTest : DrawTest() {
    private val app = RuntimeEnvironment.getApplication()
    private var lat = 12.0
    private var lng = 77.0
    private var covered by mutableStateOf(false)
    private var full by mutableStateOf(true)
    private var drawn = 0
    private val server = FakeMaps()

    @Before fun start() {
        MapLog.clear()
        FakeMaps.host()
        Nav.stop()
        Drive.forget()
        DeckSettings.reset(app)
        val net = app.getSystemService(ConnectivityManager::class.java)
        shadowOf(net.getNetworkCapabilities(net.activeNetwork)).apply {
            addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        SystemStatus.start(app)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    @After fun end() {
        Nav.stop()
        server.end()
        SystemStatus.stop(app)
        DeckSettings.reset(app)
        Drive.forget()
    }

    private fun map() = show("map", 1400, 700) {
        MapPane(
            Modifier.fillMaxSize().drawBehind { drawn++ }, full, covered,
            DeckPlace(DpOffset.Zero, DpSize(700.dp, 350.dp)), {}, {}
        )
    }

    private fun hear(kmh: Float = 40f, bearing: Float? = 0f) = TourDeckOs.onFix(Location("gps").apply {
        latitude = lat; longitude = lng; accuracy = 5f; speed = kmh / 3.6f
        if (bearing != null) { this.bearing = bearing; bearingAccuracyDegrees = 3f }
        elapsedRealtimeNanos = SystemClock.elapsedRealtime() * 1_000_000
    })

    /** One place a second, northwards at 40 km/h unless told otherwise. */
    private fun ride(screen: Shown, seconds: Int, north: Double = 0.0001, kmh: Float = 40f) = repeat(seconds) {
        lat += north
        hear(kmh)
        screen.settle()
        screen.settle()
    }

    /** On the screen, following, and with all that belongs to the beginning behind it. */
    private fun riding(): Shown = map().also { ride(it, 3); MapLog.quiet(); drawn = 0 }

    private fun shapes(source: String) = MapLog.shapes.filter { it.first == source }

    @Test fun everyPlaceMovesTheCameraOnceAndExactlyThere() {
        val screen = riding()
        repeat(10) {
            ride(screen, 1)
            val move = MapLog.moves.last()
            assertEquals("one per place", it + 1, MapLog.moves.size)
            assertEquals(lat, move.to.target!!.latitude, 1e-9)
            assertEquals(lng, move.to.target!!.longitude, 1e-9)
            assertEquals("as long as the gap between two places", 1000, move.ms)
        }
        val last = MapLog.moves.last().to
        assertEquals(15.5, last.zoom, 0.0)
        assertEquals(45.0, last.tilt, 0.0)
        assertTrue("more road ahead than behind", last.padding!![1] > 0)
    }

    /** The findings of batch 19 and 21: the camera moves, and nothing else is told, composed or drawn. */
    @Test fun aNewPlaceMovesOnlyTheCamera() {
        val screen = riding()
        val composed = Composed.during { ride(screen, 10) }
        assertEquals("camera", 10, MapLog.moves.size)
        assertEquals("sources: ${MapLog.shapes.map { it.first }}", 0, MapLog.shapes.size)
        assertEquals("layers: ${MapLog.looks}", 0, MapLog.looks.size)
        assertEquals("the style is loaded once", 0, MapLog.styles)
        assertEquals("composed again", emptyMap<String, Int>(), composed)
        assertEquals("drawn again", 0, drawn)
    }

    @Test fun aParkedMotorcycleLeavesTheMapAlone() {
        val screen = riding()
        ride(screen, 2, north = 0.0, kmh = 0f)
        MapLog.quiet()
        // GPS wanders by less than a metre.
        repeat(60) { ride(screen, 1, if (it % 2 == 0) 0.000004 else -0.000004, 0f) }
        assertEquals("a parked map draws nothing", 0, MapLog.drawn)
        ride(screen, 1)
        assertEquals("and goes on at once", 1, MapLog.moves.size)
    }

    @Test fun coveredItJumpsNowAndThenAndIsRightAtOnceWhenItIsBack() {
        val screen = riding()
        covered = true
        screen.settle()
        MapLog.quiet()
        ride(screen, 30)
        assertTrue("${MapLog.moves.size} moves in 30 s", MapLog.moves.size in 2..4)
        // The first one may still glide to where the rider was on the way out.
        assertTrue("nobody sees it glide", MapLog.moves.drop(1).all { it.ms == null })
        MapLog.quiet()
        covered = false
        screen.settle()
        assertEquals("no long glide across the town", null, MapLog.moves.first().ms)
        assertEquals(lat, MapLog.moves.last().to.target!!.latitude, 1e-9)
        MapLog.quiet()
        ride(screen, 5)
        assertEquals(5, MapLog.moves.size)
        assertTrue(MapLog.moves.all { it.ms == 1000 })
    }

    @Test fun theMapTurnsWithTheRideAndHoldsStillWhenGpsDoesNotKnowTheWay() {
        val screen = riding()
        hear(40f, 90f.also { lng += 0.0001 }); screen.settle()
        assertEquals(90.0, MapLog.moves.last().to.bearing, 0.1)
        // Standing at a light, the direction of GPS means nothing.
        lng += 0.00002
        repeat(3) { screen.settle(); screen.settle(); hear(0f, 250f) }
        screen.settle()
        assertEquals(90.0, MapLog.moves.last().to.bearing, 0.1)
    }

    @Test fun withNorthOnTopTheMapNeitherTurnsNorTilts() {
        DeckSettings.mapUp.choose(app, MapUp.North)
        val screen = riding()
        lng += 0.0001
        hear(40f, 90f)
        screen.settle()
        val move = MapLog.moves.last().to
        assertEquals(0.0, move.bearing, 0.0)
        assertEquals(0.0, move.tilt, 0.0)
        assertEquals("in the middle", 0.0, move.padding!![1], 0.0)
    }

    @Test fun withLessMotionItJumps() {
        DeckSettings.reduceMotion.choose(app, true)
        val screen = riding()
        ride(screen, 3)
        assertEquals(listOf(null, null, null), MapLog.moves.map { it.ms })
    }

    @Test fun aFingerTakesTheMapAndAButtonGivesItBack() {
        val screen = riding()
        MapLog.view.drag()
        screen.settle()
        MapLog.quiet()
        ride(screen, 5)
        assertEquals("the map stays where the rider looks", 0, MapLog.moves.size)
        assertEquals("the rider moves on it as a dot", 5, shapes("rider").count { it.second != null })
        // Standing: the same place as before has to bring the camera back too.
        MapLog.quiet()
        screen.tap("Back to my position")
        screen.settle()
        assertEquals(1, MapLog.moves.size)
        assertEquals(lat, MapLog.moves.single().to.target!!.latitude, 1e-9)
        assertEquals("the dot is gone, the arrow is back", null, shapes("rider").last().second)
        ride(screen, 3)
        assertEquals(4, MapLog.moves.size)
    }

    @Test fun zoomingKeepsTheRiderInTheMiddleAndHasAnEnd() {
        val screen = riding()
        screen.tap("Zoom in")
        assertEquals(16.5, MapLog.moves.last().to.zoom, 0.0)
        assertEquals(lat, MapLog.moves.last().to.target!!.latitude, 1e-9)
        repeat(6) { screen.tap("Zoom in") }
        assertEquals(18.5, MapLog.moves.last().to.zoom, 0.0)
        repeat(15) { screen.tap("Zoom out") }
        assertEquals(9.5, MapLog.moves.last().to.zoom, 0.0)
        MapLog.quiet()
        ride(screen, 1)
        assertEquals("the choice stays", 9.5, MapLog.moves.single().to.zoom, 0.0)
    }

    @Test fun withoutGpsTheMapStaysAndGoesOnWithTheNextPlace() {
        val screen = riding()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        screen.settle()
        assertEquals("no guess where the rider is", 0, MapLog.moves.size)
        assertEquals("grey once", listOf("rider"), MapLog.looks)
        screen.node("GPS signal lost. This is your last position.")
        repeat(20) { screen.settle() }
        assertEquals(1, MapLog.drawn)
        MapLog.quiet()
        lat += 0.002
        ride(screen, 1)
        assertEquals(1, MapLog.moves.size)
        assertEquals(lat, MapLog.moves.last().to.target!!.latitude, 1e-9)
        assertEquals("blue again, once", listOf("rider"), MapLog.looks)
        screen.node("Your position")
    }

    private fun plan(screen: Shown, vararg lines: String = arrayOf(FakeMaps.line())) {
        lat = 12.0; lng = 77.0
        Drive.forget()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        hear(0f)
        screen.settle()
        MapLog.quiet()
        Nav.plan(FakeMaps.END)
        FakeMaps.settle()
        server.answer(FakeMaps.routes(*lines))
        screen.settle()
    }

    @Test fun theWholeRouteIsShownOnceAndEveryAlternativeWithIt() {
        val screen = riding()
        plan(screen, FakeMaps.line("Test Road"), FakeMaps.line("Other Road", 90))
        assertEquals(Nav.Phase.Preview, Nav.phase)
        assertEquals("one look at all of it", listOf(true), MapLog.moves.map { it.whole })
        assertTrue("the route", shapes("route").single { it.second != null }.second.toString().contains("LineString"))
        assertEquals("the other one", 1, shapes("other-routes").count { it.second != null })
        assertEquals("the flag", 1, shapes("destination").count { it.second != null })
        MapLog.quiet()
        ride(screen, 5, 0.0)
        assertEquals("standing before the start costs nothing", 0, MapLog.drawn)
        Nav.choose(Nav.routes.last())
        screen.settle()
        assertEquals("the lines change places", 1, shapes("route").size)
        assertEquals(1, shapes("other-routes").size)
    }

    @Test fun guidanceMovesOnlyTheCameraAndLooksFartherAheadAtSpeed() {
        val screen = riding()
        plan(screen)
        Nav.start(app)
        screen.settle()
        assertEquals("back to the rider", 16.5, MapLog.moves.last().to.zoom, 0.0)
        MapLog.quiet()
        ride(screen, 20, 0.0001)
        assertEquals("the route is not drawn again for each place", 0, MapLog.shapes.size)
        assertEquals(20, MapLog.moves.size)
        ride(screen, 6, 0.00015, 60f)
        assertEquals(15.75, MapLog.moves.last().to.zoom, 0.0)
        ride(screen, 6, 0.00024, 95f)
        assertEquals(15.0, MapLog.moves.last().to.zoom, 0.0)
    }

    @Test fun aNewRouteOnTheWayReplacesTheLineOnceAndTheCameraGoesOn() {
        val screen = riding()
        plan(screen)
        Nav.start(app)
        ride(screen, 5)
        MapLog.quiet()
        // Turns off to the east, away from the line.
        repeat(8) { lng += 0.0003; hear(40f, 90f); screen.settle(); screen.settle() }
        assertEquals("the old line stays until there is a new one", 0, shapes("route").size)
        assertEquals("the camera never waits for the server", 8, MapLog.moves.size)
        server.answer(FakeMaps.routes(FakeMaps.line("New Road")))
        screen.settle()
        assertEquals("one new line", 1, shapes("route").size)
        assertEquals("no look at the whole route while riding", 0, MapLog.moves.count { it.whole })
        Nav.stop()
        screen.settle()
        assertNull("no line is left behind", shapes("route").last().second)
        assertNull(shapes("destination").last().second)
    }

    /** The end of the fade on the map, in metres from the start of the short test route. */
    private fun dimUpTo() = MapLog.fades.last().second * Nav.route!!.metres

    /** Reported in batch 23: the road behind the arrow stayed as bright as the road ahead. */
    @Test fun theRoadBehindTheArrowFadesAndTheRoadAheadStaysBright() {
        val screen = riding()
        plan(screen)
        assertTrue("all of it is bright before the start", MapLog.fades.all { it.second <= 0f })
        Nav.start(app)
        screen.settle()
        MapLog.quiet()
        var before = 0.0
        repeat(30) {
            ride(screen, 1)
            val at = Route.distance(Point(12.0, 77.0), Point(lat, lng))
            if (MapLog.fades.isEmpty()) return@repeat
            assertTrue("never beyond the arrow, which is still on its way", dimUpTo() <= at - 10)
            assertTrue("close behind it", dimUpTo() >= at - 30)
            assertTrue("only forward", dimUpTo() >= before)
            before = dimUpTo()
        }
        assertEquals("a place moves the fade once, the first one not yet", 29, MapLog.fades.size)
        assertEquals("the line itself stays as it is", 0, MapLog.shapes.size)
        assertTrue("it fades over some metres and is not cut", MapLog.fades.last().run { (second - first) * Nav.route!!.metres } in 30.0..40.0)
    }

    @Test fun neitherStandingNorWanderingNorALostGpsFadesMoreOfTheRoad() {
        val screen = riding()
        plan(screen)
        Nav.start(app)
        ride(screen, 20)
        val passed = Nav.passed
        val fade = MapLog.fades.last()
        // At a traffic light: places all around, up to nine metres off.
        repeat(40) { ride(screen, 1, if (it % 2 == 0) 0.00008 else -0.00008, 0f) }
        assertEquals("standing", passed, Nav.passed, 0.0)
        MapLog.quiet()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        screen.settle()
        assertEquals("no GPS", passed, Nav.passed, 0.0)
        assertEquals(emptyList<Pair<Float, Float>>(), MapLog.fades)
        // Riding again. Every second place is seven metres too far back.
        var before = passed
        repeat(20) {
            lat += 0.0001
            val real = lat
            if (it % 2 == 0) lat -= 0.00006
            hear()
            screen.settle(); screen.settle()
            lat = real
            assertTrue("never back to bright", Nav.passed >= before)
            before = Nav.passed
        }
        assertTrue(MapLog.fades.zipWithNext().all { (a, b) -> b.second >= a.second })
        assertTrue("and on it goes", MapLog.fades.last().second > fade.second)
    }

    /** Seen on a Galaxy S20+: after a leap the rider stood still, and the road behind stayed bright until they rode on. */
    @Test fun afterATunnelTheRoadBehindIsDimAtOnceAlsoWhenTheRiderStops() {
        val screen = riding()
        plan(screen)
        Nav.start(app)
        ride(screen, 5)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20))
        lat += 0.005
        repeat(3) { hear(40f); screen.settle(); screen.settle() }
        assertTrue("over 550 m", Nav.passed > 550)
        assertEquals(Nav.passed, dimUpTo(), 1.0)
    }

    @Test fun aNewRouteIsBrightFromItsStart() {
        val screen = riding()
        plan(screen)
        Nav.start(app)
        ride(screen, 40)
        assertTrue(dimUpTo() > 300)
        repeat(8) { lng += 0.0003; hear(40f, 90f); screen.settle(); screen.settle() }
        val left = Nav.passed
        assertTrue("beside the route nothing more is passed", left < 460)
        MapLog.quiet()
        server.answer(FakeMaps.routes(FakeMaps.line("New Road")))
        assertEquals("counted anew", 0.0, Nav.passed, 0.0)
        screen.settle()
        assertTrue("bright", MapLog.fades.first().second <= 0f)
        Nav.stop()
        assertEquals(0.0, Nav.passed, 0.0)
    }

    @Test fun underAnotherPageTheFadeRestsAndIsRightOnTheWayBack() {
        val screen = riding()
        plan(screen)
        Nav.start(app)
        ride(screen, 5)
        covered = true
        screen.settle()
        MapLog.quiet()
        ride(screen, 25)
        assertEquals(0, MapLog.fades.size)
        covered = false
        screen.settle(); screen.settle()
        assertEquals("right again", Nav.passed, dimUpTo(), 1.0)
        assertEquals("no line was made anew", 0, MapLog.shapes.size)
    }

    @Test fun aMapThatDidNotLoadIsTriedAgainOnlyWhenAsked() {
        MapLog.loads = false
        val screen = map()
        assertEquals(1, MapLog.styles)
        ride(screen, 5)
        assertEquals("not with every place", 1, MapLog.styles)
        MapLog.view.fail()
        screen.settle()
        MapLog.loads = true
        screen.tap("Try again")
        screen.settle()
        assertEquals(2, MapLog.styles)
        ride(screen, 5)
        assertEquals(2, MapLog.styles)
    }

    /** From the small panel to the whole page and back it is the same map, which stays loaded. */
    @Test fun changingItsSizeMakesNoNewMap() {
        val screen = riding()
        repeat(10) { full = !full; covered = !covered; screen.settle() }
        assertEquals(1, MapLog.views.size)
        assertEquals(0, MapLog.styles)
    }

    @Test fun everyClosedMapIsLetGo() {
        repeat(5) { map(); closeScreens() }
        assertEquals(5, MapLog.views.size)
        MapLog.views.forEach {
            assertEquals(listOf("create", "start", "resume", "pause", "stop", "destroy"), it.steps)
        }
        MapLog.quiet()
        app.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        assertTrue("nothing asks a closed map any more", MapLog.views.none { "low memory" in it.steps })
        lat += 0.001
        hear()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals("nor tells it where the rider is", 0, MapLog.drawn)
    }

    @Test fun anOpenMapForgetsWhatItDoesNotShowWhenMemoryIsShort() {
        map()
        app.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertEquals("low memory", MapLog.view.steps.last())
    }
}
