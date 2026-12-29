package app.tourdeck

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.content.Intent
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.app.ProjectionRaiseGate
import app.tourdeck.connection.CommManager.ConnectionState
import app.tourdeck.location.GpsLocationService
import app.tourdeck.main.SettingsActivity
import app.tourdeck.os.OsHost
import app.tourdeck.os.TripNumbers

/** Gives the dashboard the app's one GPS subscription and one trip, and the way into Self Auto. */
class TourHost(private val context: Context) : OsHost {
    override fun trip(): TripNumbers {
        Trip.load(context)
        return TripNumbers(Trip.metres, Trip.movingMs, Trip.averageKmh)
    }

    override fun resetTrip() = Trip.reset(context)

    override fun startDrive() = GpsLocationService.hold(context, GpsLocationService.User.DASHBOARD)

    override fun onDashboardCreated(activity: Activity, firstStart: Boolean) {
        // Also turns off the receiver's own ways of starting by itself, before Self Auto is ever opened.
        ConnectMode.prepare(activity)
        if (firstStart && !App.provide(activity).commManager.isConnected) {
            activity.addContentView(StartupView(activity), ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
    }

    override fun onDashboardResumed() = ProjectionRaiseGate.noteOurScreenInFront()

    override fun openSelfAuto(activity: Activity) {
        val state = App.provide(activity).commManager.connectionState.value
        activity.startActivity(
            if (state is ConnectionState.TransportStarted) AapProjectionActivity.intent(activity)
            else HomeActivity.connectIntent(activity)
        )
    }

    override fun openSettings(activity: Activity) =
        activity.startActivity(Intent(activity, SettingsActivity::class.java))
}
