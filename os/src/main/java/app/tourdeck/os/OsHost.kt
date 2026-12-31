package app.tourdeck.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.net.ssl.SSLSocketFactory

/** [Ready]: none is open, the next one begins with the first move. [Paused]: the rider stopped the counting. */
enum class TripState { Ready, Riding, Paused }

/**
 * [Restarted]: the stored value was damaged and it began again from 0. [Unavailable]: it cannot be read now, so nobody
 * knows it. [NotSaved]: the value is right, but the phone refuses to store it.
 */
enum class OdometerState { Ok, Restarted, Unavailable, NotSaved }

/**
 * What Android Auto is doing. [ServerOff] and [Failed] need the rider. [Disconnected]: it ran and has ended; [Off]: it was
 * not used yet.
 */
enum class SelfAutoState { Off, Starting, Connected, Reconnecting, Disconnected, ServerOff, Failed }

/** Trip numbers as the app keeps them. */
class TripNumbers(
    val metres: Float, val movingMs: Long, val averageKmh: Int, val totalMetres: Double,
    val state: TripState = TripState.Riding, val odometer: OdometerState = OdometerState.Ok,
    /** A part of this trip was not recorded, and the rider has not been told yet. */
    val gap: Boolean = false,
)

/** Everything the dashboard needs from the app around it. The app owns GPS, the trip and Android Auto. */
interface OsHost {
    fun trip(): TripNumbers
    /** Saves this trip and begins from zero. */
    fun resetTrip()

    /** The dashboard is on screen and may use GPS. Recording goes on until the app is swiped away. */
    fun startDrive()

    /** Android Auto is connected, so the user is coming back to something and not starting up. */
    val selfAutoRunning: Boolean

    /** For the dashboard to show. It never starts or stops anything by it. */
    val selfAuto: StateFlow<SelfAutoState> get() = NO_SELF_AUTO

    fun onDashboardCreated(activity: Activity)
    fun onDashboardResumed()
    /** The dashboard is no longer on screen. What was counted has to survive the end of the process. */
    fun onDashboardStopped()

    /** Opens a screen the dashboard does not draw itself. False when that was not possible. */
    fun open(activity: Activity, to: Destination): Boolean
}

private val NO_SELF_AUTO = MutableStateFlow(SelfAutoState.Off)

/** The door between the app and the dashboard. */
object TourDeckOs {
    lateinit var host: OsHost

    /**
     * Android 8 and 9 do not speak TLS 1.3 by themselves, and the route server speaks nothing else. The app brings the
     * missing part. Null means that Android's own is good enough.
     */
    var secureSockets: () -> SSLSocketFactory? = { null }

    /** The screens know no other weather than this. */
    var weather: WeatherSource = WeatherHub

    /** With a [page], the dashboard comes to the front with that one. Without, as it was left. */
    fun intent(context: Context, page: Destination? = null): Intent = Intent(context, DashboardActivity::class.java)
        .apply { if (page != null) putExtra(DashboardActivity.PAGE, page.name) }

    /** One GPS fix, from the only GPS subscription in the app. Main thread. */
    fun onFix(fix: Location) = Drive.onFix(fix)

    /** The speed now in m/s, or null when it is not known. The same one that is on the dial. */
    val speed: Float? get() = Drive.speed

    /** False while a ride cannot be measured, whatever the reason. */
    val gpsLive: Boolean get() = Drive.gps == Drive.Gps.Live

    /** A route is being driven, or will be as soon as it is worked out. That needs GPS with the screen off too. */
    val guiding: Boolean get() = Nav.guiding

    fun onAppSwipedAway(context: Context) = Nav.close(context)
}
