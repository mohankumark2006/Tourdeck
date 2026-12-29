package app.tourdeck.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** [Ready]: none is open, the next one begins with the first move. [Paused]: the rider stopped the counting. */
enum class TripState { Ready, Riding, Paused }

/**
 * [Restarted]: the stored value was damaged and it began again from 0. [Unavailable]: it cannot be read now, so nobody
 * knows it. [NotSaved]: the value is right, but the phone refuses to store it.
 */
enum class OdometerState { Ok, Restarted, Unavailable, NotSaved }

/** Trip numbers as the app keeps them. */
class TripNumbers(
    val metres: Float, val movingMs: Long, val averageKmh: Int, val totalMetres: Double,
    val state: TripState = TripState.Riding, val odometer: OdometerState = OdometerState.Ok,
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

    fun onDashboardCreated(activity: Activity)
    fun onDashboardResumed()
    /** The dashboard is no longer on screen. What was counted has to survive the end of the process. */
    fun onDashboardStopped()

    /** Opens a screen the dashboard does not draw itself. False when that was not possible. */
    fun open(activity: Activity, to: Destination): Boolean
}

/** The door between the app and the dashboard. */
object TourDeckOs {
    lateinit var host: OsHost

    /** Null until the weather module exists. */
    var weather: WeatherSource? by mutableStateOf(null)

    fun intent(context: Context) = Intent(context, DashboardActivity::class.java)

    /** One GPS fix, from the only GPS subscription in the app. Main thread. */
    fun onFix(fix: Location) = Drive.onFix(fix)

    /** The speed now in m/s, or null when it is not known. The same one that is on the dial. */
    val speed: Float? get() = Drive.speed

    /** False while a ride cannot be measured, whatever the reason. */
    val gpsLive: Boolean get() = Drive.gps == Drive.Gps.Live

    fun onAppSwipedAway() = Nav.stop()
}
