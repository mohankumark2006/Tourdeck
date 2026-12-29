package app.tourdeck

import android.app.Activity
import android.content.Context
import android.widget.Toast
import app.tourdeck.app.ProjectionRaiseGate
import app.tourdeck.location.GpsLocationService
import app.tourdeck.os.Destination
import app.tourdeck.os.OsHost
import app.tourdeck.os.TripNumbers
import app.tourdeck.utils.ToastUtils

/** Gives the dashboard the app's one GPS subscription and one trip, and the way into Self Auto. */
class TourHost(private val context: Context) : OsHost {
    override fun trip(): TripNumbers {
        Trip.load(context)
        return TripNumbers(Trip.metres, Trip.movingMs, Trip.averageKmh, Trip.totalMetres, Trip.state,
            Trip.odometer(context))
    }

    override fun resetTrip() {
        if (!Trip.reset(context)) {
            ToastUtils.showToast(context, R.string.td_trip_not_saved, Toast.LENGTH_LONG, force = true)
        }
    }

    override fun startDrive() = GpsLocationService.hold(context, GpsLocationService.User.DASHBOARD)

    override val selfAutoRunning get() = App.provide(context).commManager.isConnected

    override fun onDashboardCreated(activity: Activity) {
        // Also turns off the receiver's own ways of starting by itself, before Self Auto is ever opened.
        ConnectMode.prepare(activity)
    }

    override fun onDashboardResumed() = ProjectionRaiseGate.noteOurScreenInFront()

    override fun onDashboardStopped() {
        Trip.load(context)
        Trip.save(context)
    }

    override fun open(activity: Activity, to: Destination) = Routes.open(activity, to)
}
