package app.tourdeck.os

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.view.KeyEvent

/** One music app, as [MediaHub] sees it. Tests bring their own. */
internal interface Player {
    /** The same for the same session, also when Android hands out a new object for it. */
    val id: Any
    val app: String
    val ratingType: Int

    /** Both ask another process. [MediaHub] does so once and then waits for [Listener]. */
    fun readMetadata(): MediaMetadata?
    fun readState(): PlaybackState?

    fun listen(listener: Listener)
    fun letGo()

    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekTo(ms: Long)
    fun rate(rating: Rating)
    fun custom(action: PlaybackState.CustomAction)
    fun key(code: Int)

    interface Listener {
        fun onMetadata(data: MediaMetadata?)
        fun onState(state: PlaybackState?)
        fun onGone()
    }
}

internal class SystemPlayer(private val controller: MediaController) : Player {
    private val controls get() = controller.transportControls
    private var callback: MediaController.Callback? = null

    override val id: Any get() = controller.sessionToken ?: controller
    override val app: String get() = controller.packageName.orEmpty()
    override val ratingType get() = controller.ratingType
    override fun readMetadata() = controller.metadata
    override fun readState() = controller.playbackState

    override fun listen(listener: Player.Listener) {
        letGo()
        callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = listener.onMetadata(metadata)
            override fun onPlaybackStateChanged(state: PlaybackState?) = listener.onState(state)
            override fun onSessionDestroyed() = listener.onGone()
        }.also(controller::registerCallback)
    }

    override fun letGo() {
        callback?.let(controller::unregisterCallback)
        callback = null
    }

    override fun play() = controls.play()
    override fun pause() = controls.pause()
    override fun next() = controls.skipToNext()
    override fun previous() = controls.skipToPrevious()
    override fun seekTo(ms: Long) = controls.seekTo(ms)
    override fun rate(rating: Rating) = controls.setRating(rating)
    override fun custom(action: PlaybackState.CustomAction) = controls.sendCustomAction(action, null)
    override fun key(code: Int) {
        controller.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        controller.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}

/** The name of an app as the launcher shows it. Empty when Android hides the app from us. */
internal fun appLabel(context: Context, app: String) = try {
    val apps = context.packageManager
    apps.getApplicationLabel(apps.getApplicationInfo(app, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    ""
}
