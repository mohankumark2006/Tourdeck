package app.tourdeck.os

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android only shares the current song with apps that have notification access. This service is that access and nothing
 * more: it reads no notification.
 */
class MediaAccessService : NotificationListenerService() {
    // Allowed or taken back while the dashboard is on screen, for example next to the settings.
    override fun onListenerConnected() = MediaHub.accessChanged()
    override fun onListenerDisconnected() = MediaHub.accessChanged()
}

/**
 * Shows and controls whichever music app is playing in the background. The only place that knows music apps. It plays
 * nothing itself, takes no sound away from anyone, and sends a command only when the rider taps.
 */
object MediaHub {
    /** A music app the rider can look at. */
    class Source internal constructor(internal val id: Any, val name: String)

    var hasAccess by mutableStateOf(false)
        private set
    /** A music app is there, playing or paused. */
    var connected by mutableStateOf(false)
        private set
    /** The name of the music app, or empty. */
    var source by mutableStateOf("")
        private set
    /** Every music app there is right now, the shown one included. */
    var sources by mutableStateOf<List<Source>>(emptyList())
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var art by mutableStateOf<Bitmap?>(null)
        private set
    /** Playing, or about to: a player that loads the next song is not paused. */
    var playing by mutableStateOf(false)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var canSeek by mutableStateOf(false)
        private set
    var canPrevious by mutableStateOf(true)
        private set
    var canNext by mutableStateOf(true)
        private set
    /** Null when the music app offers other apps no way to like a song. */
    var liked by mutableStateOf<Boolean?>(null)
        private set
    /** Goes up with every report of a position, also when someone seeks in the music app itself. */
    internal var reports by mutableIntStateOf(0)
        private set

    /** What a player said last. Asking it again would go to another process, on the main thread. */
    private class Known(val player: Player, val name: String) {
        var data: MediaMetadata? = null
        var state: PlaybackState? = null
        /** The higher, the later it began to play. */
        var began = 0
        val title get() = words(TITLES)
        val artist get() = words(ARTISTS)
        val active get() = state?.state in ACTIVE
        /** Empty sessions, like those of Bluetooth and of calls, are no player. */
        val real get() = active || title.isNotEmpty()
        private fun words(keys: List<String>) = keys.firstNotNullOfOrNull { data?.getString(it)?.trim()?.ifEmpty { null } }.orEmpty()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var artJob: Job? = null
    private var artOf: MediaMetadata? = null
    private var known = emptyList<Known>()
    private var shown by mutableStateOf<Known?>(null)
    /** The one the rider picked, until another one starts to play. */
    private var picked: Any? = null
    private var starts = 0
    private var likeAction: PlaybackState.CustomAction? = null
    private var ownPackage = ""
    /** The screen this runs for. A new dashboard can start before the old one stops. */
    private var owner: Context? = null

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(players(it)) }
    private fun players(all: List<MediaController>?) = all.orEmpty().map(::SystemPlayer)

    private fun component(context: Context) = ComponentName(context, MediaAccessService::class.java)

    /** Of the app. The one of a screen keeps that screen and its map in memory, even after the listener is gone. */
    private fun manager(context: Context) = context.applicationContext.getSystemService(MediaSessionManager::class.java)

    fun start(context: Context) {
        owner = context
        ownPackage = context.packageName
        val manager = manager(context)
        hasAccess = try {
            manager.removeOnActiveSessionsChangedListener(sessions)
            manager.addOnActiveSessionsChangedListener(sessions, component(context))
            follow(players(manager.getActiveSessions(component(context))))
            true
        } catch (_: SecurityException) {
            // Also when the access was taken back: no song may stay on screen that nobody can control.
            follow(emptyList())
            false
        }
    }

    internal fun accessChanged() { owner?.let(::start) }

    fun stop(context: Context) {
        if (owner !== context) return
        owner = null
        manager(context).removeOnActiveSessionsChangedListener(sessions)
        // Nothing of now may greet the rider later.
        follow(emptyList())
    }

    /** For tests: as if nothing had ever been allowed. */
    internal fun forget() {
        owner?.let(::stop)
        hasAccess = false
    }

    /** Android's list after every change, the most important first. Players it already had keep their listener. */
    internal fun follow(all: List<Player>) {
        val old = known.associateBy { it.player.id }
        val now = all.distinctBy { it.id }.map { player -> old[player.id] ?: Known(player, label(player.app)) }
        known.filter { it !in now }.forEach { it.player.letGo() }
        known = now
        // Backwards, so that the first of several playing ones counts as the latest.
        now.filter { it.player.id !in old }.asReversed().forEach { new ->
            new.player.listen(listener(new))
            new.data = new.player.readMetadata()
            hear(new, new.player.readState())
        }
        pick()
    }

    private fun label(app: String) = owner?.let { appLabel(it, app) }.orEmpty()

    private fun listener(of: Known) = object : Player.Listener {
        override fun onMetadata(data: MediaMetadata?) {
            of.data = data
            pick()
        }

        override fun onState(state: PlaybackState?) {
            hear(of, state)
            pick()
        }

        // Android's new list can take a moment. The song goes at once.
        override fun onGone() {
            of.player.letGo()
            known = known - of
            pick()
        }
    }

    private fun hear(of: Known, state: PlaybackState?) {
        val before = of.active
        of.state = state
        if (!of.active || before) return
        of.began = ++starts
        if (of.player.id != picked && of.player.app != ownPackage) picked = null
    }

    /**
     * The one the rider picked, else the one that began to play last, else the one that was on screen. Self Auto repeats
     * the music app's song in a session of its own, so it only counts when there is no other.
     */
    private fun pick() {
        val real = known.filter { it.real }
        fun best(of: List<Known>) = of.maxByOrNull { it.began }
        val (own, others) = real.partition { it.player.app == ownPackage }
        val next = real.firstOrNull { it.player.id == picked }
            ?: best(others.filter { it.active }) ?: best(own.filter { it.active })
            ?: others.firstOrNull { it === shown } ?: best(others) ?: best(own)
        shown = next
        val list = others.ifEmpty { own }
        if (sources.map { it.id } != list.map { it.player.id }) sources = list.map { Source(it.player.id, it.name) }
        show(next)
    }

    fun isShown(source: Source) = shown?.player?.id == source.id

    /** Looks at another music app. It changes nothing about what is playing. */
    fun choose(source: Source) {
        picked = source.id
        pick()
    }

    private fun show(now: Known?) {
        val state = now?.state
        connected = now != null
        source = now?.name.orEmpty()
        title = now?.title.orEmpty()
        artist = now?.artist.orEmpty()
        durationMs = now?.data?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        playing = now?.active == true
        canSeek = can(PlaybackState.ACTION_SEEK_TO)
        // A player that says nothing about its buttons may still have them. Without a player Android finds the last one.
        val silent = (state?.actions ?: 0L) == 0L
        canPrevious = silent || can(PlaybackState.ACTION_SKIP_TO_PREVIOUS)
        canNext = silent || can(PlaybackState.ACTION_SKIP_TO_NEXT)
        reports++
        findLike(now)
        showArt(now?.data)
    }

    private fun can(action: Long) = (shown?.state?.actions ?: 0L) and action != 0L

    private fun showArt(data: MediaMetadata?) {
        if (data === artOf) return
        val sameSong = data != null && SONG.all { data.getString(it) == artOf?.getString(it) }
        artOf = data
        artJob?.cancel()
        val picture = SongArt.bitmap(data)
        val address = if (picture == null) SongArt.address(data) else null
        if (picture != null && !SongArt.tooLarge(picture)) {
            // Many players send the same picture again and again.
            if (art?.sameAs(picture) != true) art = picture
            return
        }
        // Never the picture of the song before.
        if (!sameSong || (picture == null && address == null)) art = null
        val context = owner?.applicationContext
        if (picture == null && (address == null || context == null)) return
        artJob = scope.launch {
            art = withContext(Dispatchers.IO) {
                if (picture != null) SongArt.shrink(picture) else SongArt.load(context!!, address!!)
            }
        }
    }

    /**
     * Players bring a button of their own, or take a rating, as Android intends. The button counts first: Spotify also
     * says that it takes ratings, but never tells which one a song has, and its button does tell.
     */
    private fun findLike(now: Known?) {
        val action = now?.state?.customActions?.firstOrNull { isLike("${it.action} ${it.name}") != null }
        likeAction = action
        val rates = now != null && can(PlaybackState.ACTION_SET_RATING) && now.player.ratingType in RATINGS
        val rating = if (rates) now?.data?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.takeIf { it.isRated } else null
        val rated = when (rating?.ratingStyle) {
            Rating.RATING_HEART -> rating.hasHeart()
            Rating.RATING_THUMB_UP_DOWN -> rating.isThumbUp
            else -> false
        }
        liked = when {
            action != null -> rated || isLike("${action.action} ${action.name}") == true
            rates -> rated
            else -> null
        }
    }

    fun like() {
        val player = shown?.player ?: return
        val already = liked ?: return
        val action = likeAction
        when {
            action != null -> player.custom(action)
            player.ratingType == Rating.RATING_HEART -> player.rate(Rating.newHeartRating(!already))
            already -> player.rate(Rating.newUnratedRating(Rating.RATING_THUMB_UP_DOWN))
            else -> player.rate(Rating.newThumbRating(true))
        }
    }

    /** Players report a position only now and then, so work out where the song is right now. */
    fun positionMs(): Long {
        val state = shown?.state ?: return 0L
        // While it loads, the song stands still.
        val moves = state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0
        val since = if (moves) SystemClock.elapsedRealtime() - state.lastPositionUpdateTime else 0L
        return (state.position + (since * state.playbackSpeed).toLong()).coerceIn(0L, durationMs)
    }

    fun seekTo(ms: Long) {
        if (canSeek) shown?.player?.seekTo(ms.coerceIn(0L, durationMs))
    }

    /** Says play or pause where the player knows the words. The key for both could do the opposite after a late report. */
    fun playPause(context: Context) {
        val player = shown?.player
        when {
            player != null && playing && can(PlaybackState.ACTION_PAUSE) -> player.pause()
            player != null && !playing && can(PlaybackState.ACTION_PLAY) -> player.play()
            else -> key(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    fun next(context: Context) {
        if (can(PlaybackState.ACTION_SKIP_TO_NEXT)) shown?.player?.next() else key(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun previous(context: Context) {
        if (can(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) shown?.player?.previous()
        else key(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    /** To the player on screen. Without one, Android wakes the last used player. */
    private fun key(context: Context, code: Int) {
        shown?.let { return it.player.key(code) }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private val ACTIVE = setOf(
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING, PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM
    )
    private val RATINGS = setOf(Rating.RATING_HEART, Rating.RATING_THUMB_UP_DOWN)
    private val TITLES = listOf(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
    private val ARTISTS = listOf(
        MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
        MediaMetadata.METADATA_KEY_AUTHOR
    )
    private val SONG = listOf(
        MediaMetadata.METADATA_KEY_MEDIA_ID, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_ARTIST,
        MediaMetadata.METADATA_KEY_ALBUM
    )

    /** False or true for a button that likes or unlikes, null for any other button. */
    internal fun isLike(words: String): Boolean? {
        val text = words.lowercase()
        if (Regex("dislike|radio|playlist").containsMatchIn(text)) return null
        if (!Regex("like|heart|favou?rite|library|collection|thumbs?.?up").containsMatchIn(text)) return null
        return Regex("unlike|remove|unfavou?rite|unheart").containsMatchIn(text)
    }

    /** The page of Android where the rider allows it. Not every phone has the newer one for a single app. */
    fun openAccessSettings(context: Context) =
        context.tryOpen(accessSettings(context)) || context.tryOpen(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    private fun accessSettings(context: Context) =
        // Before Android 11 there is only the list of all apps.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            component(context).flattenToString()
        )
}
