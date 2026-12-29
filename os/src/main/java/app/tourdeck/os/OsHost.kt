package app.tourdeck.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.location.Location

/** Trip numbers as the app keeps them. */
class TripNumbers(val metres: Float, val movingMs: Long, val averageKmh: Int)

/** Everything the dashboard needs from the app around it. The app owns GPS, the trip and Android Auto. */
interface OsHost {
    fun trip(): TripNumbers
    fun resetTrip()

    /** The dashboard is on screen and may use GPS. Recording goes on until the app is swiped away. */
    fun startDrive()

    /** Android Auto is connected, so the user is coming back to something and not starting up. */
    val selfAutoRunning: Boolean

    fun onDashboardCreated(activity: Activity)
    fun onDashboardResumed()
    fun openSelfAuto(activity: Activity)
    fun openSettings(activity: Activity)
}

/** The door between the app and the dashboard. */
object TourDeckOs {
    lateinit var host: OsHost

    fun intent(context: Context) = Intent(context, DashboardActivity::class.java)

    /** One GPS fix, from the only GPS subscription in the app. Main thread. */
    fun onFix(fix: Location) = Drive.onFix(fix)

    fun onAppSwipedAway() = Nav.stop()
}
