package app.tourdeck.location

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.tourdeck.R
import app.tourdeck.Routes
import app.tourdeck.Trip
import app.tourdeck.os.Destination
import app.tourdeck.os.TourDeckOs
import app.tourdeck.utils.AppLog

/**
 * The only GPS subscription in the app. It runs while at least one [User] holds it. The dashboard
 * keeps recording with the screen off, so for it the service runs in the foreground; Self Auto has
 * a foreground service of its own. Main thread only.
 */
class GpsLocationService : Service() {
    enum class User { DASHBOARD, SELF_AUTO }

    private var gpsLocation: GpsLocation? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = this
        // Android kills the app if a foreground start is not answered, even when nobody needs it any more.
        if (intent?.getBooleanExtra(EXTRA_FOREGROUND, false) == true && !goForeground()) users -= User.DASHBOARD
        if (User.DASHBOARD !in users) leaveForeground()
        if (users.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val gps = gpsLocation ?: GpsLocation(this).also { gpsLocation = it }
        gps.start()
        return START_NOT_STICKY
    }

    // Swiping the app away ends the recording, so GPS never drains the battery unnoticed.
    override fun onTaskRemoved(rootIntent: Intent?) {
        TourDeckOs.onAppSwipedAway()
        release(this, User.DASHBOARD)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Ended by Android and not by us: whoever still holds it asks again, the dashboard as soon as fixes stay away.
        if (users.isNotEmpty()) AppLog.w("GpsLocationService: ended while held by $users")
        if (running === this) running = null
        gpsLocation?.stop()
        Trip.save(this)
    }

    override fun onBind(intent: Intent): IBinder? = null

    /**
     * False when Android does not let it run: the permission was taken back between the start and now (Android 14), or the
     * app went to the background in that moment (Android 12).
     */
    private fun goForeground(): Boolean {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
            true
        } catch (e: SecurityException) {
            AppLog.e("GpsLocationService: not allowed to run", e)
            false
        } catch (e: IllegalStateException) {
            AppLog.e("GpsLocationService: not allowed from the background", e)
            false
        }
    }

    private fun leaveForeground() = ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.td_recording_channel), NotificationManager.IMPORTANCE_LOW))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(app.tourdeck.os.R.drawable.os_ic_map)
            .setContentTitle(getString(if (Trip.paused) R.string.td_recording_paused else R.string.td_recording))
            .setContentText(getString(
                if (Trip.paused) R.string.td_recording_paused_detail else R.string.td_recording_detail))
            .setContentIntent(PendingIntent.getActivity(this, 0,
                Routes.intent(this, Destination.Home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val EXTRA_FOREGROUND = "foreground"
        private const val CHANNEL = "trip"
        // 1, 2, 42, 43 and 99 belong to Self Auto.
        private const val NOTIFICATION_ID = 5

        private val users = mutableSetOf<User>()
        private var running: GpsLocationService? = null

        fun hold(context: Context, user: User) {
            val intent = Intent(context, GpsLocationService::class.java)
            if (user == User.DASHBOARD) {
                // Android 14 refuses a location service without the permission.
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) return
                start(user) { ContextCompat.startForegroundService(context, intent.putExtra(EXTRA_FOREGROUND, true)) }
            } else {
                start(user) { context.startService(intent) }
            }
            AppLog.i("GpsLocationService: held by $users")
        }

        /**
         * Android 8 refuses a plain start from the background, Android 12 also one for the foreground. The dashboard asks
         * again when it is next on screen, so a refusal is not worth a crash in the middle of a ride.
         */
        private fun start(user: User, ask: () -> Unit) {
            val held = !users.add(user)
            try {
                ask()
            } catch (e: IllegalStateException) {
                AppLog.w("GpsLocationService: Android refused the start for $user")
                if (!held) users -= user
            }
        }

        /** The trip was paused or goes on, and the notification has to say so. */
        fun onTripChanged() {
            if (User.DASHBOARD in users) running?.goForeground()
        }

        fun release(context: Context, user: User) {
            if (!users.remove(user)) return
            AppLog.i("GpsLocationService: held by $users")
            // Not started yet: onStartCommand sees that nobody is left and stops by itself.
            val service = running ?: return
            if (users.isEmpty()) context.stopService(Intent(context, GpsLocationService::class.java))
            else if (user == User.DASHBOARD) service.leaveForeground()
        }
    }
}
