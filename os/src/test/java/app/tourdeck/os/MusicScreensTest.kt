package app.tourdeck.os

import android.app.Activity
import android.media.session.PlaybackState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric

/** The card and the page, drawn, with a made-up music app. */
class MusicScreensTest : DrawTest() {
    private val screen = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val one = FakePlayer("one.app")
    private val two = FakePlayer("two.app")
    private val red = { c: Int -> c == 0xffff0000.toInt() }

    @Before fun start() = MediaHub.start(screen)
    @After fun end() = MediaHub.forget()

    @Test fun theCardShowsTheSongAndFollowsIt() {
        MediaHub.follow(listOf(one.song("Morning Ride", "Test Band", FakePlayer.picture(0xffff0000.toInt())).plays(60_000)))
        val card = show("music-song", 540, 360) { MusicCard(Modifier.fillMaxSize()) }
        assertTrue("picture", count(card.picture, red) > 200)
        assertTrue(card.texts().map { it.first }.containsAll(listOf("Morning Ride", "Test Band", "3:20")))
        card.node("Pause")
        one.pauses(61_000); one.song("Evening Ride", "Test Band"); card.settle()
        card.node("Play")
        val texts = card.texts().map { it.first }
        assertTrue("$texts", "Evening Ride" in texts && "Morning Ride" !in texts && "1:01" in texts)
        assertEquals("the default picture", 0, count(draw("music-no-art", 540, 360) { MusicCard(Modifier.fillMaxSize()) }, red))
        MediaHub.follow(emptyList()); card.settle()
        card.node("Nothing playing")
    }

    @Test fun missingNamesAreSaidAndNotMadeUp() {
        MediaHub.follow(listOf(one.song(null, null, ms = 0).plays()))
        val card = show("music-unknown", 540, 360) { MusicCard(Modifier.fillMaxSize()) }
        assertTrue(card.texts().map { it.first }.containsAll(listOf("Unknown song", "Unknown artist", "-:--")))
    }

    @Test fun longNamesStayInTheirPlace() {
        MediaHub.follow(listOf(one.song("A very long song name that goes on and on (Remastered Deluxe Anniversary Edition)", "One artist, another artist and a whole orchestra with a long name").plays()))
        for (size in listOf(1f, 1.3f)) {
            val card = show("music-long-$size", 540, 360) { TextSize(size) { MusicCard(Modifier.fillMaxSize()) } }
            card.texts().forEach { (text, it) -> assertFalse("$text is cut through", it.didOverflowHeight && it.lineCount == 0) }
            val inside = card.nodes().map { it.boundsInRoot }
            assertTrue(inside.all { it.left >= 0 && it.right <= 540 && it.bottom <= 360 })
            card.node("Next"); card.node("Pause")
        }
    }

    @Test fun theButtonsReachThePlayer() {
        MediaHub.follow(listOf(one.song("First").plays()))
        val card = show("music-buttons", 540, 360) { MusicCard(Modifier.fillMaxSize()) }
        card.tap("Pause"); card.tap("Next"); card.tap("Previous")
        assertEquals(listOf("pause", "next", "previous"), one.did)
        one.did.clear()
        val line = card.node("Position in the song").boundsInRoot
        card.tap(line.center.x, line.center.y)
        assertEquals(1, one.did.size)
        assertEquals(100_000.0, one.did.single().removePrefix("seek ").toDouble(), 3_000.0)
    }

    @Test fun thePageShowsWhichPlayerAndChangesIt() {
        MediaHub.follow(listOf(one.song("First").plays(), two.song("Second").pauses()))
        val page = show("music-page", 1500, 640) { MusicScreen(Modifier.fillMaxSize()) }
        page.tap("Music app 1/2")
        assertTrue("Second" in page.texts().map { it.first })
        page.node("Music app 2/2")
        assertTrue(one.did.isEmpty() && two.did.isEmpty())
        val alone = show("music-page-one", 1500, 640) { MediaHub.follow(listOf(one)); MusicScreen(Modifier.fillMaxSize()) }
        assertTrue("Music app" in alone.texts().map { it.first })
    }

    /** Reported in batch 23. The card and the page say the same, a refused tap changes nothing, and an app without favourites is told so. */
    @Test fun theHeartShowsWhatTheMusicAppSays() {
        fun FakePlayer.saved(yes: Boolean) = state(PlaybackState.STATE_PLAYING, actions = FakePlayer.ALL) {
            addCustomAction(if (yes) "REMOVE" else "ADD", if (yes) "Remove from collection" else "Add to collection", 1)
        }
        MediaHub.follow(listOf(one.song("First").saved(false)))
        val card = show("music-heart", 540, 360) { MusicCard(Modifier.fillMaxSize()) }
        card.tap("Add to favourites")
        card.settle()
        assertEquals(listOf("custom ADD"), one.did)
        card.node("Add to favourites")
        one.saved(true); card.settle()
        card.node("Remove from favourites")
        val page = show("music-heart-page", 1500, 640) { MusicScreen(Modifier.fillMaxSize()) }
        page.node("Remove from favourites")
        page.tap("Remove from favourites")
        assertEquals("custom REMOVE", one.did.last())
        one.did.clear()
        one.plays(); card.settle(); page.settle()
        card.node("This music app offers no favourites"); page.node("This music app offers no favourites")
        card.node("This music app offers no favourites").boundsInRoot.center.let { card.tap(it.x, it.y) }
        assertTrue("grey and without effect", one.did.isEmpty())
        MediaHub.follow(emptyList()); card.settle()
        assertTrue("no music, no heart", card.nodes().none { "favourites" in it.config.toString() })
    }
}
