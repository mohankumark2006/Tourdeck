package app.tourdeck

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import app.tourdeck.aap.AapService
import app.tourdeck.app.ProjectionRaiseGate
import app.tourdeck.location.GpsLocationService
import app.tourdeck.os.Destination
import app.tourdeck.os.OsHost
import app.tourdeck.os.SelfAutoState
import app.tourdeck.os.TripNumbers
import app.tourdeck.utils.ToastUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Gives the dashboard the app's one GPS subscription and one trip, and the way into Self Auto. */
class TourHost(private val context: Context) : OsHost {
    override fun trip(): TripNumbers {
        Trip.load(context)
        return TripNumbers(Trip.metres, Trip.movingMs, Trip.averageKmh, Trip.totalMetres, Trip.state,
            Trip.odometer(context), Recording.unseen(context))
    }

    override fun resetTrip() {
        if (!Trip.reset(context)) {
            ToastUtils.showToast(context, R.string.td_trip_not_saved, Toast.LENGTH_LONG, force = true)
        }
    }

    override fun startDrive() = GpsLocationService.hold(context, GpsLocationService.User.DASHBOARD)

    private val comm get() = App.provide(context).commManager

    override val selfAuto: StateFlow<SelfAutoState> by lazy {
        fun now() = SelfAuto.stateOf(comm.connectionState.value, PhoneLink.problem.value, isPhone())
        combine(comm.connectionState, PhoneLink.problem) { _, _ -> now() }
            .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), SharingStarted.WhileSubscribed(), now())
    }

    private fun isPhone() = ConnectMode.current(context) == ConnectMode.PHONE

    override val selfAutoRunning get() = comm.isConnected

    override fun onDashboardCreated(activity: Activity) {
        // Also turns off the receiver's own ways of starting by itself, before Self Auto is ever opened.
        ConnectMode.prepare(activity)
    }

    override fun onDashboardResumed() {
        ProjectionRaiseGate.noteOurScreenInFront()
        SelfAuto.onDashboardShown()
        // Dialling again would bring Android Auto up over the dashboard.
        PhoneLink.onRetriesCalledOff()
        // The session can have ended before the dashboard was in front. The other order is handled by the service.
        if (AapService.instance != null && SelfAuto.isIdle(comm.connectionState.value, PhoneLink.problem.value, isPhone())) {
            context.stopService(Intent(context, AapService::class.java))
        }
    }

    override fun onDashboardStopped() {
        Trip.load(context)
        Trip.save(context)
    }

    override fun open(activity: Activity, to: Destination) = Routes.open(activity, to)
}
