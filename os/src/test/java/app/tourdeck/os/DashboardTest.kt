package app.tourdeck.os

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.location.Location
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.time.Duration

/**
 * The whole dashboard as the app starts it: the real activity with all its cards, pages and the map panel. Made up are the
 * phone around it (GPS, Bluetooth, calls, player, weather) and the inside of the map library.
 */
@Config(
    instrumentedPackages = [MapLog.PACKAGE],
    shadows = [FakeLoader::class, FakeThreads::class, FakeMapLibre::class, FakeMapView::class, FakeMap::class, FakeUiSettings::class,
        FakeStyle::class, FakeAnySource::class, FakeSource::class, FakeLayer::class, FakeLineLayer::class, FakeCircleLayer::class,
        FakeSymbolLayer::class]
)
class DashboardTest : DrawTest() {
    private val app = RuntimeEnvironment.getApplication()
    private val radio = FakeRadio()
    private val line = FakeLine()
    private val opened = mutableListOf<Destination>()
    private var gpsAsked = 0
    private var numbers = TripNumbers(18_600f, 1_800_000, 37, 24_100.0)
    private var lat = 12.0

    private val sky = object : WeatherSource {
        override var now: Weather by mutableStateOf(WeatherSamples.report())
        override val busy = false
        override fun refresh() = Unit
    }

    private val host = object : OsHost {
        override fun trip() = numbers
        override fun resetTrip() = Unit
        override fun startDrive() { gpsAsked++ }
        override val selfAutoRunning = false
        override fun onDashboardCreated(activity: Activity) = Unit
        override fun onDashboardResumed() = Unit
        override fun onDashboardStopped() = Unit
        override fun open(activity: Activity, to: Destination): Boolean { opened += to; return true }
    }

    private val running = mutableListOf<Screen>()

    /** These tests never use the internet. */
    private fun offline() {
        MapServices.fetch = { throw UnknownHostException("test") }
        MetNorway.fetch = { _, _ -> throw UnknownHostException("test") }
    }

    @Before fun phone() {
        MapLog.clear()
        offline()
        TourDeckOs.host = host
        TourDeckOs.weather = sky
        BluetoothHub.radioOf = { radio }
        BluetoothHub.reading = Dispatchers.Main
        CallHub.lineOf = { line }
        CallHub.working = Dispatchers.Main
        Nav.stop()
        Drive.forget()
        DeckSettings.reset(app)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        idle(1000)
    }

    @After fun hangUp() {
        running.toList().forEach { it.close() }
        Nav.stop()
        MediaHub.forget()
        MapServices.fetch = MapServices::download
        MetNorway.fetch = Http::get
        TourDeckOs.weather = WeatherHub
        BluetoothHub.radioOf = ::AndroidBluetooth
        BluetoothHub.reading = Dispatchers.IO
        CallHub.lineOf = ::AndroidCalls
        CallHub.working = Dispatchers.IO
        DeckSettings.reset(app)
        Drive.forget()
    }

    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** One dashboard on the screen. */
    private inner class Screen(saved: Bundle? = null, intent: Intent = TourDeckOs.intent(app)) {
        val controller: ActivityController<DashboardActivity> = Robolectric.buildActivity(DashboardActivity::class.java, intent)
        val activity: DashboardActivity get() = controller.get()
        val shown: Shown

        init {
            controller.create(saved)
            val view = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ComposeView
            val frames = Frames()
            view.setParentCompositionContext(view.createLifecycleAwareWindowRecomposer(frames.context, activity.lifecycle))
            controller.start().resume().visible()
            running += this
            shown = Shown(view, Bitmap.createBitmap(1800, 800, Bitmap.Config.ARGB_8888), frames)
            repeat(3) { shown.settle() }
        }

        fun settle() = repeat(2) { shown.settle() }
        fun says(name: String) = shown.nodes().any {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true ||
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == name } == true
        }
        fun has(name: String) = assertTrue("$name on ${words()}", says(name))
        fun hasNot(name: String) = assertFalse("$name on ${words()}", says(name))
        private fun words() = shown.texts().map { it.first }
        fun box(name: String) = shown.node(name).boundsInRoot
        fun draw() = shown.record()
        fun picture(name: String) {
            shown.picture.eraseColor(0)
            activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0).draw(Canvas(shown.picture))
            java.io.File("build/cards/${RuntimeEnvironment.getApiLevel()}-$name.png").apply { parentFile!!.mkdirs() }.outputStream()
                .use { shown.picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        /** Ends as Android does it: what is to be kept is asked for after the stop. */
        fun closeAndSave(): Bundle {
            running -= this
            controller.pause().stop()
            return Bundle().also { controller.saveInstanceState(it); controller.destroy() }
        }
        fun close() { running -= this; controller.pause().stop().destroy() }
    }

    private fun fix(kmh: Float, north: Double = 0.0001) {
        lat += north
        TourDeckOs.onFix(Location("gps").apply {
            latitude = lat; longitude = 77.0; accuracy = 5f; speed = kmh / 3.6f; bearing = 0f; bearingAccuracyDegrees = 3f
            elapsedRealtimeNanos = SystemClock.elapsedRealtime() * 1_000_000
        })
    }

    /** One place a second, as GPS does. */
    private fun ride(on: Screen, seconds: Int, kmh: Float = 40f, north: Double = 0.0001) = repeat(seconds) { fix(kmh, north); on.settle() }

    private fun player(title: String, artist: String = "Test Artist", playing: Boolean = true, name: String = "music.app"): MediaController {
        val controller = MediaController(app, MediaSession(app, name).sessionToken)
        shadowOf(controller).setPackageName(name)
        play(controller, title, artist, playing)
        shadowOf(app.getSystemService(MediaSessionManager::class.java)).addController(controller)
        return controller
    }

    private fun play(on: MediaController, title: String, artist: String = "Test Artist", playing: Boolean = true) {
        val song = MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist).putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000).build()
        val state = PlaybackState.Builder().setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 0, 1f).build()
        shadowOf(on).setMetadata(song)
        shadowOf(on).setPlaybackState(state)
        shadowOf(on).callbacks.toList().forEach { it.onMetadataChanged(song); it.onPlaybackStateChanged(state) }
        idle()
    }

    /** What Android still knows of this app's dashboard. */
    private fun held() = listOf(
        "receivers" to shadowOf(app).registeredReceivers.count { it.broadcastReceiver.javaClass.name.startsWith("app.tourdeck") },
        "networks" to shadowOf(app.getSystemService(ConnectivityManager::class.java)).networkCallbacks.size,
        "bluetooth" to if (radio.onChange != null) 1 else 0,
        "calls" to if (line.heard) 1 else 0,
    )

    // ---- How it looks ----

    /** The order of batch 3: map left, dial in the middle, music over weather on the right, the ride below. */
    @Test fun everyPartIsThereAndInItsPlace() {
        val screen = Screen()
        ride(screen, 3)
        listOf("TOUR DECK OS", "Home", "Navigation", "Music", "Apps", "Settings", "Where to?", "40 kilometres per hour",
            "Your position", "Play", "24°C", "24.1 km", "18.6 km", "GPS working").forEach(screen::has)
        val dial = screen.box("40 kilometres per hour")
        assertTrue(screen.box("Home").right < screen.box("Your position").left)
        assertTrue(screen.box("Your position").right < dial.left)
        assertTrue(dial.right < screen.box("Play").left)
        assertTrue(screen.box("Play").bottom < screen.box("24°C").top)
        assertTrue(dial.bottom - dial.height * 0.1f < screen.box("24.1 km").top)
        screen.picture("dashboard")
    }

    @Test fun theDialTheNumberAndItsWordsSayTheSame() {
        val screen = Screen()
        for (kmh in listOf(20f, 45f, 80f, 60f)) {
            ride(screen, 1, kmh, kmh * 0.0000025)
            assertEquals(kmh.toInt(), Drive.speedKmh)
            screen.has("${kmh.toInt()} kilometres per hour")
        }
        DeckSettings.speedUnit.choose(app, SpeedUnit.Mph)
        screen.settle()
        screen.has("37 miles per hour")
        idle(6000)
        screen.settle()
        screen.has("Speed unknown. GPS signal lost")
        ride(screen, 1, 60f)
        screen.has("37 miles per hour")
    }

    // ---- What it costs ----

    /** Batch 21: with nothing new there is nothing to work out, to draw or to tell the map. */
    @Test fun nothingHappensWhileNothingChanges() {
        val screen = Screen()
        ride(screen, 3)
        ride(screen, 3, 0f, 0.0)
        MapLog.quiet()
        val composed = Composed.during { ride(screen, 15, 0f, 0.0) }
        assertEquals(emptyMap<String, Int>(), composed)
        assertEquals("the map", 0, MapLog.drawn)
    }

    @Test fun aRideAtOneSpeedMovesOnlyTheCamera() {
        val screen = Screen()
        ride(screen, 3)
        MapLog.quiet()
        val composed = Composed.during { ride(screen, 10) }
        assertEquals(emptyMap<String, Int>(), composed)
        assertEquals(10, MapLog.moves.size)
        assertEquals(10, MapLog.drawn)
    }

    @Test fun aNewSpeedConcernsOnlyTheDial() {
        val screen = Screen()
        ride(screen, 3)
        val composed = Composed.during { listOf(50f, 62f, 71f).forEach { ride(screen, 1, it) } }
        assertTrue("$composed", "Speedometer" in composed)
        listOf("Dashboard", "Header", "Rail", "MapPane", "NavOverlay", "MusicCard", "WeatherCard", "RideBar", "Dial").forEach {
            assertFalse("$it in $composed", it in composed)
        }
    }

    @Test fun moreMetresConcernOnlyTheRideBarAndOnlyWhenTheTextChanges() {
        val screen = Screen()
        ride(screen, 3)
        fun ridden(metres: Float) = Composed.during {
            numbers = TripNumbers(metres, 1_800_000, 37, 24_100.0)
            ride(screen, 1)
        }
        assertEquals("the same hundred metres", emptyMap<String, Int>(), ridden(18_650f))
        val composed = ridden(18_710f)
        screen.has("18.7 km")
        assertTrue("$composed", "RideBar" in composed)
        listOf("Dashboard", "Header", "MapPane", "MusicCard", "Speedometer").forEach { assertFalse("$it in $composed", it in composed) }
    }

    @Test fun aNewSongConcernsOnlyTheMusicCard() {
        val music = player("First")
        val screen = Screen()
        ride(screen, 2)
        screen.has("First")
        val composed = Composed.during { play(music, "Second"); screen.settle() }
        screen.has("Second")
        screen.hasNot("First")
        listOf("Dashboard", "Header", "MapPane", "WeatherCard", "RideBar", "Speedometer").forEach { assertFalse("$it in $composed", it in composed) }
    }

    // ---- What changes on it ----

    @Test fun everyCardFollowsItsNews() {
        val screen = Screen()
        ride(screen, 2)
        screen.has("Nothing playing")
        val music = player("Song", "Singer")
        MediaHub.accessChanged()
        screen.settle()
        screen.has("Song"); screen.has("Pause")
        play(music, "Song", "Singer", playing = false)
        screen.settle()
        screen.has("Play")

        sky.now = Weather.Unavailable(WeatherProblem.NoInternet)
        screen.settle()
        screen.hasNot("24°C"); screen.has(WeatherProblem.NoInternet.title)
        sky.now = WeatherSamples.report(WeatherSamples.hour(0, 31.0))
        screen.settle()
        screen.has("31°C")

        val before = BluetoothHub.now.value.summary
        screen.has(before)
        radio.connected = listOf(link(1)); radio.tell()
        screen.settle()
        assertEquals(BluetoothState.Connected, BluetoothHub.now.value.state)
        screen.has(BluetoothHub.now.value.summary)
        radio.power = BluetoothPower.Off; radio.tell()
        screen.settle()
        assertEquals(BluetoothState.Off, BluetoothHub.now.value.state)
        screen.has(BluetoothHub.now.value.summary)
    }

    @Test fun settingsShowAtOnceAndWithoutANewMap() {
        val screen = Screen()
        ride(screen, 2)
        DeckSettings.musicCard.choose(app, false)
        DeckSettings.weatherCard.choose(app, false)
        screen.settle()
        screen.hasNot("Play"); screen.hasNot("24°C")
        screen.has("40 kilometres per hour"); screen.has("24.1 km")
        DeckSettings.musicCard.choose(app, true)
        DeckSettings.weatherCard.choose(app, true)
        DeckSettings.distanceUnit.choose(app, DistanceUnit.Miles)
        DeckSettings.temperatureUnit.choose(app, TemperatureUnit.Fahrenheit)
        screen.settle()
        screen.has("Play"); screen.has("76°F"); screen.has("14.9 mi")
        assertEquals(1, MapLog.views.size)
        assertEquals(1, MapLog.styles)
    }

    // ---- Pages ----

    private val pages = listOf(Destination.Navigation, Destination.Music, Destination.Apps)

    private fun back(on: Screen) { on.activity.onBackPressedDispatcher.onBackPressed(); on.settle() }

    @Test fun everyPageOpensAndLeadsBackToTheSameDashboard() {
        val screen = Screen()
        ride(screen, 2)
        for (page in pages) {
            screen.shown.tap(page.label); screen.settle()
            screen.hasNot("40 kilometres per hour")
            back(screen)
            ride(screen, 1)
            screen.has("40 kilometres per hour")
        }
        screen.shown.tap("Settings"); screen.settle()
        assertEquals("only what was tapped", listOf(Destination.Settings), opened)
    }

    @Test fun goingThroughThePagesAgainAndAgainLeavesNothingBehind() {
        val screen = Screen()
        ride(screen, 2)
        fun round() {
            pages.forEach { screen.shown.tap(it.label); screen.shown.settle() }
            screen.shown.tap("Home"); screen.settle()
        }
        round()
        val nodes = screen.shown.nodes(false).size
        val listening = held()
        val threads = Thread.activeCount()
        repeat(15) { round(); fix(40f) }
        screen.settle()
        assertEquals("parts on the screen", nodes, screen.shown.nodes(false).size)
        assertEquals(listening, held())
        assertEquals("one map", 1, MapLog.views.size)
        assertEquals("loaded once", 1, MapLog.styles)
        assertTrue("threads: $threads, then ${Thread.activeCount()}", Thread.activeCount() <= threads + 2)
        screen.has("40 kilometres per hour")
    }

    @Test fun quickTapsEndOnTheLastPage() {
        val screen = Screen()
        ride(screen, 2)
        repeat(5) { pages.forEach { screen.shown.tap(it.label) } }
        screen.settle()
        assertEquals(1, MapLog.views.size)
        // Apps is open: its own way to the calls is there, and the dial is not.
        screen.has("Phone")
        screen.hasNot("40 kilometres per hour")
    }

    /** The pictures of a movement are drawn again, but nothing is worked out again for them. */
    @Test fun aMovementComposesThePagesOnceAndKeepsMapMusicAndRide() {
        player("Song")
        val screen = Screen()
        ride(screen, 2)
        val asked = gpsAsked
        val made = Composed.during { screen.shown.tap("Music"); screen.settle() }
        assertTrue("$made", made.getValue("MusicScreen") in 1..2)
        // The background is asked for once in every round: the page is picked, the pages change places, the new one is there.
        assertTrue("$made", made.getValue("deckBackground") <= 3)
        screen.has("Song")
        ride(screen, 3)
        screen.shown.tap("Home"); screen.settle()
        screen.has("Song"); screen.has("40 kilometres per hour")
        assertEquals("the map where it was", lat, MapLog.moves.last().to.target!!.latitude, 1e-9)
        assertEquals(asked, gpsAsked)
        assertEquals(1, MapLog.views.size)
        assertEquals(1, MapLog.styles)
        assertTrue(opened.isEmpty())
    }

    @Test fun whileAPageCoversItTheMapRestsAndGuidanceGoesOn() {
        val server = FakeMaps()
        try {
            val screen = Screen()
            repeat(2) { fix(0f, 0.0); screen.settle() }
            Nav.plan(FakeMaps.END)
            FakeMaps.settle()
            server.answer(FakeMaps.routes())
            Nav.start(app)
            ride(screen, 3)
            screen.shown.tap("Music"); screen.settle()
            MapLog.quiet()
            val left = Nav.toNext
            ride(screen, 20)
            assertTrue("${MapLog.drawn} for a map nobody sees", MapLog.drawn <= 4)
            assertEquals("every place counts for the turn", left - 20 * 11.1, Nav.toNext, 3.0)
            screen.shown.tap("Home"); screen.settle()
            assertEquals(lat, MapLog.moves.last().to.target!!.latitude, 1e-9)
        } finally { server.end(); offline() }
    }

    // ---- Calls ----

    @Test fun aCallLiesOverEveryPageAndLeavesItAsItWas() {
        val music = player("Song")
        line.names["+911234"] = "Asha"
        val screen = Screen()
        ride(screen, 2)
        for (page in listOf(Destination.Home) + pages) {
            screen.shown.tap(page.label); screen.settle()
            line.rings()
            screen.settle()
            listOf("Incoming call", "Asha", "Answer", "Reject").forEach(screen::has)
            screen.shown.tap("Reject"); screen.settle()
            line.becomes(LineState.Idle)
            idle(CallHub.SHOWN_MS); screen.settle()
            screen.hasNot("Incoming call")
            ride(screen, 1)
            if (page == Destination.Home) screen.has("40 kilometres per hour") else screen.hasNot("40 kilometres per hour")
        }
        assertEquals(4, line.did.count { it == "end" })
        assertEquals("the music is left to Android", PlaybackState.STATE_PLAYING, music.playbackState!!.state)
    }

    @Test fun anAnsweredCallTakesThePlaceOfTheWeatherOnly() {
        val screen = Screen()
        ride(screen, 2)
        line.rings(); screen.settle()
        screen.shown.tap("Answer"); screen.settle()
        line.becomes(LineState.OffHook); ride(screen, 1)
        listOf("On a call", "End", "40 kilometres per hour", "Play", "24.1 km").forEach(screen::has)
        screen.hasNot("24°C")
        line.becomes(LineState.Idle); idle(CallHub.SHOWN_MS); screen.settle()
        screen.has("24°C")
    }

    // ---- Coming and going ----

    @Test fun inTheBackgroundNothingListensAndTheReturnIsAsBefore() {
        player("Song")
        val screen = Screen()
        ride(screen, 2)
        val listening = held()
        assertEquals(listOf(1, 1, 1, 1), listening.map { it.second })
        repeat(10) {
            screen.controller.pause().stop()
            assertEquals("hidden", listOf(0, 0, 0, 0), held().map { it.second })
            screen.controller.restart().resume(); screen.settle()
            assertEquals(listening, held())
        }
        ride(screen, 1)
        listOf("40 kilometres per hour", "Song", "24°C").forEach(screen::has)
        assertEquals(1, MapLog.views.size)
        assertEquals(1, MapLog.styles)
    }

    /** Batch 20: a dashboard made anew must not leave the old one, its map or its listeners behind. */
    @Test fun madeAnewAgainAndAgainOnlyTheLastOneIsLeft() {
        player("Song")
        var screen = Screen()
        ride(screen, 2)
        val listening = held()
        screen.shown.tap("Music"); screen.settle()
        val threads = Thread.activeCount()
        repeat(8) {
            val saved = screen.closeAndSave()
            screen = Screen(saved)
            assertEquals(listening, held())
        }
        screen.hasNot("40 kilometres per hour")
        screen.has("Song")
        assertEquals(9, MapLog.views.size)
        assertEquals("maps still open", 1, MapLog.views.count { "destroy" !in it.steps })
        MapLog.quiet()
        screen.shown.tap("Home"); screen.settle()
        ride(screen, 5)
        assertTrue("only one map is told: ${MapLog.moves.size}", MapLog.moves.size in 5..6)
        assertTrue("threads: $threads, then ${Thread.activeCount()}", Thread.activeCount() <= threads + 2)
    }

    @Test fun aRunningRouteSurvivesANewDashboard() {
        val server = FakeMaps()
        try {
            val first = Screen()
            repeat(2) { fix(0f, 0.0); first.settle() }
            Nav.plan(FakeMaps.END)
            FakeMaps.settle()
            server.answer(FakeMaps.routes())
            Nav.start(app)
            ride(first, 3)
            val saved = first.closeAndSave()
            fix(40f)
            assertEquals("guidance needs no screen", Nav.Phase.Driving, Nav.phase)
            MapLog.quiet()
            val second = Screen(saved)
            assertEquals("not asked again", 1, server.asked.size)
            second.has("Turn right onto East Road")
            assertEquals("the line is back", 1, MapLog.shapes.count { it.first == "route" && it.second != null })
        } finally { server.end(); offline() }
    }

    /** A long day: the helmet, the player, calls, the weather and the pages keep changing. Nothing may pile up. */
    @Test fun hundredsOfChangesLeaveNothingBehind() {
        val music = player("Song 0")
        val sessions = shadowOf(app.getSystemService(MediaSessionManager::class.java))
        line.names["+911234"] = "Asha"
        val screen = Screen()
        fun hour(at: Int) {
            radio.connected = if (at % 2 == 0) listOf(link(1)) else emptyList()
            radio.tell()
            if (at % 5 == 0) { sessions.clearControllers(); idle(); sessions.addController(music); idle() }
            play(music, "Song $at", playing = at % 3 != 0)
            sky.now = WeatherSamples.report(WeatherSamples.hour(0, 10.0 + at % 20))
            if (at % 10 == 0) { line.rings(); line.becomes(LineState.OffHook); line.becomes(LineState.Idle); idle(CallHub.SHOWN_MS) }
            pages.random(kotlin.random.Random(at)).let { screen.shown.tap(it.label) }
            screen.shown.tap("Home")
            fix(40f)
        }
        repeat(20) { hour(it) }
        screen.settle()
        val nodes = screen.shown.nodes(false).size
        val listening = held()
        val callbacks = shadowOf(music).callbacks.size
        val threads = Thread.activeCount()
        // As many as before, so that it ends in the same state.
        repeat(100) { hour(it + 20) }
        screen.settle()
        assertEquals("parts on the screen", nodes, screen.shown.nodes(false).size)
        assertEquals(listening, held())
        assertEquals("listeners of the player", callbacks, shadowOf(music).callbacks.size)
        assertTrue("threads: $threads, then ${Thread.activeCount()}", Thread.activeCount() <= threads + 2)
        assertEquals("Android was asked once each", listOf(1, 1), listOf(radio.listens, line.listens))
        assertEquals(1, MapLog.views.size)
        listOf("Song 119", "29°C", "40 kilometres per hour").forEach(screen::has)
    }

    // ---- What it asks for and opens ----

    @Test fun nothingButATapOpensAnything() {
        val screen = Screen()
        ride(screen, 20)
        repeat(3) { screen.controller.pause().stop().restart().resume(); screen.settle() }
        line.rings(); line.becomes(LineState.Idle)
        assertEquals("above all not Self Auto", emptyList<Destination>(), opened)
        assertNull(shadowOf(screen.activity).nextStartedActivity)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun thePlaceIsAskedForOnceAndNothingElseWithIt() {
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val first = Screen()
        val asked = shadowOf(first.activity).lastRequestedPermission!!.requestedPermissions.toList()
        val expected = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION) +
            if (RuntimeEnvironment.getApiLevel() >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        assertEquals(expected, asked)
        first.has("Location is not allowed")
        assertEquals("no GPS without the right", 0, gpsAsked)
        Access.onAnswer(first.activity, mapOf(Manifest.permission.ACCESS_FINE_LOCATION to false))
        first.close()
        val second = Screen()
        assertNull("a no is a no", shadowOf(second.activity).lastRequestedPermission)
    }

    /** Seen on a Galaxy S20+ (Android 13): right after the installation Android makes the first screen anew, boot screen and all. */
    @Test fun thePlaceIsStillAskedForWhenAndroidMakesTheFirstScreenAnew() {
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val launcher = Intent(Intent.ACTION_MAIN).setClass(app, DashboardActivity::class.java)
        val first = Screen(intent = launcher)
        assertNull("not over the boot screen", shadowOf(first.activity).lastRequestedPermission)
        val second = Screen(first.closeAndSave(), launcher)
        assertEquals(
            Manifest.permission.ACCESS_FINE_LOCATION,
            shadowOf(second.activity).lastRequestedPermission?.requestedPermissions?.first()
        )
        val third = Screen(second.closeAndSave(), launcher)
        assertNull("the question is still open, one is enough", shadowOf(third.activity).lastRequestedPermission)
    }
}
