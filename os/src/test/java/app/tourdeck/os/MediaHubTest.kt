package app.tourdeck.os

import android.app.Activity
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** A made-up music app. What it is told to do is in [did]; it obeys nothing by itself. */
internal class FakePlayer(override val app: String = "music.app", override val id: Any = Any()) : Player {
    override var ratingType = Rating.RATING_NONE
    var data: MediaMetadata? = null
    var state: PlaybackState? = null
    var reads = 0
    val did = mutableListOf<String>()
    var listener: Player.Listener? = null

    override fun readMetadata() = data.also { reads++ }
    override fun readState() = state
    override fun listen(listener: Player.Listener) { this.listener = listener }
    override fun letGo() { listener = null }
    override fun play() { did += "play" }
    override fun pause() { did += "pause" }
    override fun next() { did += "next" }
    override fun previous() { did += "previous" }
    override fun seekTo(ms: Long) { did += "seek $ms" }
    override fun rate(rating: Rating) {
        did += if (rating.ratingStyle == Rating.RATING_HEART) "heart ${rating.hasHeart()}" else "thumb ${rating.isRated && rating.isThumbUp}"
    }
    override fun custom(action: PlaybackState.CustomAction) { did += "custom ${action.action}" }
    override fun key(code: Int) { did += "key $code" }

    fun song(title: String?, artist: String? = "Artist", art: Bitmap? = null, ms: Long = 200_000, more: MediaMetadata.Builder.() -> Unit = {}): FakePlayer {
        data = MediaMetadata.Builder().apply {
            title?.let { putString(MediaMetadata.METADATA_KEY_TITLE, it) }
            artist?.let { putString(MediaMetadata.METADATA_KEY_ARTIST, it) }
            art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
            putLong(MediaMetadata.METADATA_KEY_DURATION, ms)
            more()
        }.build()
        listener?.onMetadata(data)
        return this
    }

    fun state(kind: Int, at: Long = 0, actions: Long = ALL, speed: Float = 1f, more: PlaybackState.Builder.() -> Unit = {}): FakePlayer {
        state = PlaybackState.Builder().setState(kind, at, speed).setActions(actions).apply(more).build()
        listener?.onState(state)
        return this
    }
    fun plays(at: Long = 0) = state(PlaybackState.STATE_PLAYING, at)
    fun pauses(at: Long = 0) = state(PlaybackState.STATE_PAUSED, at)

    companion object {
        const val ALL = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        fun picture(color: Int, size: Int = 40): Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    }
}

/** What the dashboard makes of music apps. Spotify and the like take part only on a real Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class MediaHubTest {
    private val app = RuntimeEnvironment.getApplication()
    private val screen = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val one = FakePlayer("one.app")
    private val two = FakePlayer("two.app")

    @Before fun start() = MediaHub.start(screen)
    @After fun end() = MediaHub.forget()

    private fun settle() = repeat(20) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }

    @Test fun findsPlayersAndLeavesEmptySessionsOut() {
        MediaHub.follow(listOf(FakePlayer("bluetooth"), one.song("First").pauses()))
        assertTrue(MediaHub.connected)
        assertEquals("First", MediaHub.title)
        assertEquals("Artist", MediaHub.artist)
        assertFalse(MediaHub.playing)
        assertEquals(1, MediaHub.sources.size)
    }

    @Test fun withoutAPlayerThereIsNothing() {
        MediaHub.follow(emptyList())
        assertFalse(MediaHub.connected)
        assertEquals("", MediaHub.title + MediaHub.artist + MediaHub.source)
        assertEquals(0L, MediaHub.durationMs + MediaHub.positionMs())
        assertNull(MediaHub.art); assertNull(MediaHub.liked)
        assertFalse(MediaHub.canSeek)
        MediaHub.seekTo(5); MediaHub.like()
        assertTrue("but Play may wake the last one", MediaHub.canNext)
    }

    @Test fun thePlayerThatStartsLastIsShown() {
        MediaHub.follow(listOf(one.song("First").plays(), two.song("Second").pauses()))
        assertEquals("First", MediaHub.title)
        two.plays()
        assertEquals("while the first one still plays", "Second", MediaHub.title)
        one.pauses(); two.pauses()
        assertEquals("both paused: it stays", "Second", MediaHub.title)
        one.song("First B")
        assertEquals("Second", MediaHub.title)
        one.plays()
        assertEquals("First B", MediaHub.title)
        assertTrue("looking on changes nothing", one.did.isEmpty() && two.did.isEmpty())
    }

    @Test fun theRiderCanPickAPlayer() {
        MediaHub.follow(listOf(one.song("First").plays(), two.song("Second").pauses()))
        MediaHub.choose(MediaHub.sources[1])
        assertEquals("Second", MediaHub.title)
        one.plays(5_000)
        assertEquals("a report is no new start", "Second", MediaHub.title)
        assertTrue("nothing was started or stopped", one.did.isEmpty() && two.did.isEmpty())
        MediaHub.playPause(app)
        assertEquals(listOf("play"), two.did)
        one.pauses(); one.plays()
        assertEquals("a new start takes over", "First", MediaHub.title)
    }

    @Test fun selfAutoOnlyCountsAlone() {
        val own = FakePlayer(app.packageName).song("Repeated").plays()
        MediaHub.follow(listOf(own, one.song("First").plays()))
        assertEquals("First", MediaHub.title)
        assertEquals(1, MediaHub.sources.size)
        MediaHub.follow(listOf(own))
        assertEquals("Repeated", MediaHub.title)
    }

    @Test fun aNewSongLeavesNothingOfTheOldOne() {
        val red = FakePlayer.picture(0xffff0000.toInt())
        MediaHub.follow(listOf(one.song("First", "Somebody", red).plays(90_000)))
        assertSame(red, MediaHub.art)
        one.song("Second", null, ms = 0)
        assertEquals("Second", MediaHub.title)
        assertEquals("", MediaHub.artist)
        assertNull("not the old picture", MediaHub.art)
        assertEquals(0L, MediaHub.durationMs)
        assertEquals("no length, no place in it", 0L, MediaHub.positionMs())
        one.song(null, null)
        assertTrue("it still plays", MediaHub.connected)
        assertEquals("", MediaHub.title)
        one.pauses()
        assertFalse("paused and without a name it is nothing", MediaHub.connected)
    }

    @Test fun otherNamesForTitleAndArtistCountToo() {
        MediaHub.follow(listOf(one.song("  ", "") {
            putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "Shown title")
            putString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST, "Band")
        }.plays()))
        assertEquals("Shown title", MediaHub.title)
        assertEquals("Band", MediaHub.artist)
    }

    @Test fun theSamePictureIsNotDrawnAgainAndAHugeOneShrinks() {
        val red = FakePlayer.picture(0xffff0000.toInt())
        MediaHub.follow(listOf(one.song("First", art = red).plays()))
        one.song("First", art = FakePlayer.picture(0xffff0000.toInt()))
        assertSame(red, MediaHub.art)
        one.song("Second", art = FakePlayer.picture(0xff00ff00.toInt(), 2000))
        assertNull("not the one before while it is worked on", MediaHub.art)
        settle()
        assertEquals(SongArt.MOST_PX, MediaHub.art!!.width)
        one.song("Third", art = FakePlayer.picture(0xff0000ff.toInt(), 2000))
        one.song("Fourth")
        settle()
        assertNull("a late picture of another song", MediaHub.art)
    }

    @Test fun aPictureFromTheWebIsNotFetched() {
        MediaHub.follow(listOf(one.song("First") { putString(MediaMetadata.METADATA_KEY_ART_URI, "https://example.org/a.jpg") }.plays()))
        assertNull(SongArt.address(one.data))
        one.song("First") { putString(MediaMetadata.METADATA_KEY_ART_URI, "content://not.there/1") }
        settle()
        assertNull(MediaHub.art)
    }

    @Test fun playAndPauseSayWhatTheyMean() {
        MediaHub.follow(listOf(one.song("First").plays()))
        MediaHub.playPause(app)
        one.pauses()
        MediaHub.playPause(app)
        assertEquals(listOf("pause", "play"), one.did)
        one.did.clear()
        one.state(PlaybackState.STATE_PLAYING, actions = PlaybackState.ACTION_PLAY_PAUSE)
        MediaHub.playPause(app)
        assertEquals(listOf("key ${KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE}"), one.did)
    }

    @Test fun loadingTheNextSongIsNotPaused() {
        MediaHub.follow(listOf(one.song("First").plays()))
        one.state(PlaybackState.STATE_BUFFERING, 3_000)
        assertTrue(MediaHub.playing)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals("but the song stands still", 3_000L, MediaHub.positionMs())
    }

    @Test fun skippingOnlyWhereThePlayerOffersIt() {
        MediaHub.follow(listOf(one.song("First").plays()))
        MediaHub.next(app); MediaHub.previous(app)
        assertEquals(listOf("next", "previous"), one.did)
        one.state(PlaybackState.STATE_PLAYING, actions = PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT)
        assertTrue(MediaHub.canNext)
        assertFalse(MediaHub.canPrevious)
        one.did.clear()
        one.state(PlaybackState.STATE_PLAYING, actions = 0)
        assertTrue("a silent player gets the key", MediaHub.canPrevious)
        MediaHub.next(app)
        assertEquals(listOf("key ${KeyEvent.KEYCODE_MEDIA_NEXT}"), one.did)
    }

    @Test fun seekingOnlyWhereThePlayerOffersIt() {
        MediaHub.follow(listOf(one.song("First").plays()))
        MediaHub.seekTo(50_000); MediaHub.seekTo(900_000)
        assertEquals("never past the end", listOf("seek 50000", "seek 200000"), one.did)
        one.did.clear()
        one.state(PlaybackState.STATE_PLAYING, actions = PlaybackState.ACTION_PAUSE)
        assertFalse(MediaHub.canSeek)
        MediaHub.seekTo(50_000)
        assertTrue(one.did.isEmpty())
    }

    @Test fun thePositionRunsOnlyWhileItPlays() {
        MediaHub.follow(listOf(one.song("First").plays(10_000)))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(15_000.0, MediaHub.positionMs().toDouble(), 50.0)
        val reports = MediaHub.reports
        one.pauses(120_000)
        assertTrue("the line has to look again", MediaHub.reports > reports)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(120_000L, MediaHub.positionMs())
        one.state(PlaybackState.STATE_PLAYING, -1)
        assertEquals("unknown is not before the start", 0L, MediaHub.positionMs().coerceAtMost(0))
        one.state = PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 7_000, 1f, 0).build()
        one.listener!!.onState(one.state)
        assertEquals("without a time of the report", 7_000L, MediaHub.positionMs())
    }

    @Test fun aLikeInTheWaysPlayersKnow() {
        one.ratingType = Rating.RATING_HEART
        val rate = FakePlayer.ALL or PlaybackState.ACTION_SET_RATING
        MediaHub.follow(listOf(one.song("First") { putRating(MediaMetadata.METADATA_KEY_USER_RATING, Rating.newHeartRating(true)) }
            .state(PlaybackState.STATE_PLAYING, actions = rate)))
        assertEquals(true, MediaHub.liked)
        MediaHub.like()
        two.ratingType = Rating.RATING_THUMB_UP_DOWN
        MediaHub.follow(listOf(two.song("Second").state(PlaybackState.STATE_PLAYING, actions = rate)))
        assertEquals(false, MediaHub.liked)
        MediaHub.like()
        two.song("Second") { putRating(MediaMetadata.METADATA_KEY_USER_RATING, Rating.newThumbRating(true)) }
        assertEquals(true, MediaHub.liked)
        MediaHub.like()
        two.song("Second") { putRating(MediaMetadata.METADATA_KEY_USER_RATING, Rating.newThumbRating(false)) }
        assertEquals("a dislike is no like", false, MediaHub.liked)
        assertEquals(listOf("heart false"), one.did)
        assertEquals(listOf("thumb true", "thumb false"), two.did)
        two.state(PlaybackState.STATE_PLAYING) { addCustomAction("ADD_TO_COLLECTION", "Add to Liked Songs", 1) }
        MediaHub.like()
        assertEquals("custom ADD_TO_COLLECTION", two.did.last())
        two.plays()
        assertNull("not offered", MediaHub.liked)
    }

    /**
     * Reported in batch 23, and seen with Spotify on a Galaxy S20+: it says that it takes ratings, never tells one, and has
     * a button of its own. The heart stayed empty for a saved song, and a tap did nothing.
     */
    @Test fun aButtonOfItsOwnCountsMoreThanARatingThatIsNeverTold() {
        val rate = FakePlayer.ALL or PlaybackState.ACTION_SET_RATING
        fun FakePlayer.saved(yes: Boolean) = state(PlaybackState.STATE_PLAYING, actions = rate) {
            addCustomAction("SHUFFLE", "Toggle shuffle", 1)
            if (yes) addCustomAction("REMOVE_FROM_COLLECTION", "Remove from collection", 1)
            else addCustomAction("ADD_TO_COLLECTION", "Add to collection", 1)
            addCustomAction("RADIO", "Start radio", 1)
        }
        one.ratingType = Rating.RATING_THUMB_UP_DOWN
        MediaHub.follow(listOf(one.song("First").saved(true)))
        assertEquals("the song is saved", true, MediaHub.liked)
        MediaHub.like()
        assertEquals("by its own button, and no rating", listOf("custom REMOVE_FROM_COLLECTION"), one.did)
        assertEquals("nothing is shown before the music app says so", true, MediaHub.liked)
        one.saved(false)
        assertEquals(false, MediaHub.liked)
        MediaHub.like()
        assertEquals("custom ADD_TO_COLLECTION", one.did.last())
        assertEquals("a tap that is refused is no success", false, MediaHub.liked)
        one.saved(true)
        assertEquals(true, MediaHub.liked)
        one.song("Next").saved(false)
        assertEquals("the next song has its own", false, MediaHub.liked)
    }

    @Test fun aToldRatingAlsoCountsBesideAButton() {
        one.ratingType = Rating.RATING_HEART
        MediaHub.follow(listOf(one.song("First") { putRating(MediaMetadata.METADATA_KEY_USER_RATING, Rating.newHeartRating(true)) }
            .state(PlaybackState.STATE_PLAYING, actions = FakePlayer.ALL or PlaybackState.ACTION_SET_RATING) {
                addCustomAction("LIKE", "Like", 1)
            }))
        assertEquals(true, MediaHub.liked)
    }

    @Test fun aClosedPlayerIsGoneAtOnce() {
        MediaHub.follow(listOf(one.song("First").plays(), two.song("Second").pauses()))
        one.listener!!.onGone()
        assertEquals("Second", MediaHub.title)
        assertNull(one.listener)
        two.listener!!.onGone()
        assertFalse(MediaHub.connected)
        assertEquals("", MediaHub.title)
        assertTrue("the other one was not started", two.did.isEmpty())
    }

    /** A call, another app or a lost headset: the music app pauses itself. The dashboard shows it and stays quiet. */
    @Test fun anInterruptionIsShownAndNeverUndone() {
        MediaHub.follow(listOf(one.song("First").plays(30_000)))
        val sound = shadowOf(app.getSystemService(AudioManager::class.java))
        val asked = sound.lastAudioFocusRequest
        one.pauses(31_000)
        assertFalse(MediaHub.playing)
        // The headset is unplugged, Android tells everyone.
        app.sendBroadcast(android.content.Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        MediaHub.stop(screen); MediaHub.start(screen)
        MediaHub.follow(listOf(one))
        assertFalse(MediaHub.playing)
        assertTrue("no command by itself", one.did.isEmpty())
        assertSame("takes the sound from nobody", asked, sound.lastAudioFocusRequest)
    }

    @Test fun knownPlayersAreNotAskedAgain() {
        MediaHub.follow(listOf(one.song("First").plays()))
        val listener = one.listener
        repeat(5) { MediaHub.follow(listOf(FakePlayer("one.app", one.id), two)) }
        assertEquals(1, one.reads)
        assertSame(listener, one.listener)
        assertEquals(1, two.reads)
        MediaHub.follow(listOf(two))
        assertNull("let go", one.listener)
    }

    @Test fun inTheBackgroundNothingListens() {
        MediaHub.follow(listOf(one.song("First").plays()))
        MediaHub.stop(screen)
        assertNull(one.listener)
        assertEquals("nothing old on the way back", "", MediaHub.title)
        MediaHub.start(screen)
        MediaHub.follow(listOf(one.song("Second").plays()))
        assertEquals("Second", MediaHub.title)
    }

    @Test fun quickSongChangesEndWithTheLastOne() {
        MediaHub.follow(listOf(one.song("0").plays()))
        val began = SystemClock.uptimeMillis()
        repeat(500) { one.song("$it", art = FakePlayer.picture(it, 8)); one.plays() }
        assertEquals("499", MediaHub.title)
        assertEquals(1, one.reads)
        assertTrue(SystemClock.uptimeMillis() - began < 1000)
        assertNotSame(null, MediaHub.art)
    }
}

/** The access that Android gives and takes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], shadows = [MediaAccessTest.Sessions::class])
class MediaAccessTest {
    /** As Android does it: without the access every question is an error. */
    @org.robolectric.annotation.Implements(MediaSessionManager::class)
    class Sessions : org.robolectric.shadows.ShadowMediaSessionManager() {
        @org.robolectric.annotation.Implementation
        override fun getActiveSessions(component: android.content.ComponentName): List<android.media.session.MediaController> {
            if (!allowed) throw SecurityException("Missing permission to control media.")
            return emptyList()
        }
    }
    private val screen = Robolectric.buildActivity(Activity::class.java).setup().get()
    @After fun end() { MediaHub.forget(); allowed = true }

    @Test fun deniedIsSaidAndHarmless() {
        allowed = false
        MediaHub.start(screen)
        assertFalse(MediaHub.hasAccess)
        assertFalse(MediaHub.connected)
        assertNull("no settings page opens by itself", shadowOf(screen).nextStartedActivity)
        MediaHub.openAccessSettings(screen)
        assertTrue(shadowOf(screen).nextStartedActivity.action!!.contains("NOTIFICATION_LISTENER"))
    }

    @Test fun takenBackWhileASongIsOnScreen() {
        allowed = true
        MediaHub.start(screen)
        assertTrue(MediaHub.hasAccess)
        val player = FakePlayer().song("First").plays()
        MediaHub.follow(listOf(player))
        allowed = false
        MediaHub.accessChanged()
        assertFalse(MediaHub.hasAccess)
        assertEquals("", MediaHub.title)
        assertNull(player.listener)
        allowed = true
        MediaHub.accessChanged()
        assertTrue("and given again without a restart", MediaHub.hasAccess)
    }

    private companion object { var allowed = true }
}
