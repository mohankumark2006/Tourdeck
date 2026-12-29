package app.tourdeck.os

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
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
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var art by mutableStateOf<Bitmap?>(null)
    var playing by mutableStateOf(false)
    var durationMs by mutableLongStateOf(0L)

    private var controller: MediaController? = null
    private var ownPackage = ""

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = show()
        override fun onPlaybackStateChanged(state: PlaybackState?) = show()
        override fun onSessionDestroyed() = pick(emptyList())
    }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }

    private fun component(context: Context) = ComponentName(context, MediaAccessService::class.java)

    fun start(context: Context) {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        hasAccess = try {
            manager.removeOnActiveSessionsChangedListener(sessions)
            manager.addOnActiveSessionsChangedListener(sessions, component(context))
            ownPackage = context.packageName
            pick(manager.getActiveSessions(component(context)))
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun stop(context: Context) {
        context.getSystemService(MediaSessionManager::class.java)
            .removeOnActiveSessionsChangedListener(sessions)
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun pick(all: List<MediaController>) {
        controller?.unregisterCallback(callback)
        // Self Auto repeats the music app's song in a session of its own, so the real player comes first.
        val list = all.sortedBy { it.packageName == ownPackage }
        controller = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull()
        controller?.registerCallback(callback)
        show()
    }

    private fun show() {
        val data = controller?.metadata
        title = data?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        artist = data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        durationMs = data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
    }

    /** Players report a position only now and then, so work out where the song is right now. */
    fun positionMs(): Long {
        val state = controller?.playbackState ?: return 0L
        val since = if (playing) SystemClock.elapsedRealtime() - state.lastPositionUpdateTime else 0L
        return (state.position + (since * state.playbackSpeed).toLong()).coerceIn(0L, durationMs.coerceAtLeast(0L))
    }

    fun seekTo(ms: Long) {
        controller?.transportControls?.seekTo(ms)
    }

    /** Media keys also wake the last used player when nothing is active. */
    fun key(context: Context, code: Int) {
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    fun accessSettings(context: Context) =
        // Before Android 11 there is only the list of all apps.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            component(context).flattenToString()
        )
}
