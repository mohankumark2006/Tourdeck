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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Android only shares the current song with apps that have notification access. */
class MediaAccessService : NotificationListenerService()

/** Shows and controls whichever music app is playing in the background. */
object MediaHub {
    var hasAccess by mutableStateOf(false)
        private set
    /** A music app is there, playing or paused. */
    var connected by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var art by mutableStateOf<Bitmap?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var canSeek by mutableStateOf(false)
        private set
    /** Null when the music app offers other apps no way to like a song. */
    var liked by mutableStateOf<Boolean?>(null)
        private set

    private var controller: MediaController? = null
    // Kept from the last report, because asking the controller goes to another process.
    private var state by mutableStateOf<PlaybackState?>(null)
    private var likeAction: PlaybackState.CustomAction? = null
    private var ownPackage = ""
    /** The screen this runs for. A new dashboard can start before the old one stops. */
    private var owner: Any? = null

    /** Every player there is, so a second one that starts takes over by itself. */
    private var players = emptyList<MediaController>()

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pick()
        override fun onPlaybackStateChanged(state: PlaybackState?) = pick()
        // Android sends the new list of players next.
        override fun onSessionDestroyed() = Unit
    }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    private fun component(context: Context) = ComponentName(context, MediaAccessService::class.java)

    fun start(context: Context) {
        owner = context
        val manager = context.getSystemService(MediaSessionManager::class.java)
        hasAccess = try {
            manager.removeOnActiveSessionsChangedListener(sessions)
            manager.addOnActiveSessionsChangedListener(sessions, component(context))
            ownPackage = context.packageName
            follow(manager.getActiveSessions(component(context)))
            true
        } catch (_: SecurityException) {
            // Also when the access was taken back: no song may stay on screen that nobody can control.
            follow(emptyList())
            false
        }
    }

    fun stop(context: Context) {
        if (owner !== context) return
        owner = null
        context.getSystemService(MediaSessionManager::class.java)
            .removeOnActiveSessionsChangedListener(sessions)
        players.forEach { it.unregisterCallback(callback) }
        players = emptyList()
        controller = null
    }

    private fun follow(all: List<MediaController>) {
        players.forEach { it.unregisterCallback(callback) }
        // Self Auto repeats the music app's song in a session of its own, so the real player comes first.
        players = all.sortedBy { it.packageName == ownPackage }
        players.forEach { it.registerCallback(callback) }
        pick()
    }

    /** The player that plays, or else the one with a song. Empty sessions, like Bluetooth's, are no player. */
    private fun pick() {
        controller = players.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: players.firstOrNull { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrEmpty() }
        show()
    }

    private fun show() {
        val data = controller?.metadata
        title = data?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        artist = data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        durationMs = data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val now = controller?.playbackState
        state = now
        connected = controller != null
        playing = now?.state == PlaybackState.STATE_PLAYING
        canSeek = can(PlaybackState.ACTION_SEEK_TO)
        findLike(data)
    }

    private fun can(action: Long) = (state?.actions ?: 0L) and action != 0L

    /** Players either take a heart rating, as Android intends, or bring a button of their own. */
    private fun findLike(data: MediaMetadata?) {
        likeAction = null
        liked = null
        if (can(PlaybackState.ACTION_SET_RATING) && controller?.ratingType == Rating.RATING_HEART) {
            val rating = data?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)
            liked = rating?.isRated == true && rating.hasHeart()
            return
        }
        val action = state?.customActions?.firstOrNull { isLike("${it.action} ${it.name}") != null } ?: return
        likeAction = action
        liked = isLike("${action.action} ${action.name}")
    }

    fun like() {
        val controls = controller?.transportControls ?: return
        val action = likeAction
        if (action != null) controls.sendCustomAction(action, null)
        else controls.setRating(Rating.newHeartRating(liked != true))
    }

    /** Players report a position only now and then, so work out where the song is right now. */
    fun positionMs(): Long {
        val state = state ?: return 0L
        val since = if (playing) SystemClock.elapsedRealtime() - state.lastPositionUpdateTime else 0L
        return (state.position + (since * state.playbackSpeed).toLong()).coerceIn(0L, durationMs.coerceAtLeast(0L))
    }

    fun seekTo(ms: Long) {
        controller?.transportControls?.seekTo(ms)
    }

    /** To the player on screen. Without one, Android wakes the last used player. */
    fun key(context: Context, code: Int) {
        controller?.let {
            it.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            it.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            return
        }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** False or true for a button that likes or unlikes, null for any other button. */
    internal fun isLike(words: String): Boolean? {
        val text = words.lowercase()
        if (Regex("dislike|radio|playlist").containsMatchIn(text)) return null
        if (!Regex("like|heart|favou?rite|library|collection|thumbs?.?up").containsMatchIn(text)) return null
        return Regex("unlike|remove|unfavou?rite|unheart").containsMatchIn(text)
    }

    fun accessSettings(context: Context) =
        // Before Android 11 there is only the list of all apps.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            component(context).flattenToString()
        )
}
