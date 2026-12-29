package app.tourdeck

import android.app.NotificationManager
import android.content.Context
import android.net.wifi.WifiManager
import app.tourdeck.connection.CommManager
import app.tourdeck.decoder.audio.AudioDecoder
import app.tourdeck.decoder.video.DeviceMemoryProfile
import app.tourdeck.decoder.video.VideoDecoder
import app.tourdeck.connection.carkey.CarKeysManager
import app.tourdeck.utils.SUExecutor
import app.tourdeck.utils.Settings
import app.tourdeck.aap.NightOverlayState

class AppComponent(private val app: App) {

    val settings = Settings(app)
    // A function, not a reading: this decoder is a process singleton, so anything resolved here
    // once would outlive every settings change the user makes.
    val videoDecoder = VideoDecoder(settings) {
        DeviceMemoryProfile.readWithOverride(app, settings.debugForceMemoryProfile)
    }
    val audioDecoder = AudioDecoder()
    val nightOverlayState = NightOverlayState()

    /**
     * The auxiliary display's decoder, built once a session advertises a second video sink. Its own
     * instance, because MediaCodec renders to one surface and the two streams differ.
     */
    @Volatile
    var auxVideoDecoder: VideoDecoder? = null
        private set

    /** Builds the auxiliary decoder on first use and hands back the same one after. */
    @Synchronized
    fun requireAuxVideoDecoder(): VideoDecoder =
        auxVideoDecoder ?: VideoDecoder(settings) {
            DeviceMemoryProfile.readWithOverride(app, settings.debugForceMemoryProfile)
        }.also { auxVideoDecoder = it }

    val notificationManager: NotificationManager
        get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val wifiManager: WifiManager
        get() = app.getSystemService(Context.WIFI_SERVICE) as WifiManager

    val commManager = CommManager(app, settings, audioDecoder, videoDecoder)

    val suExecutor = SUExecutor()

    val carKeysManager = CarKeysManager()

    init {
        commManager.keyLearning = { carKeysManager.isLearning }
    }
}
