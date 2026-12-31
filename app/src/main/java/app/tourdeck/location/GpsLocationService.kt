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
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.tourdeck.R
import app.tourdeck.Recording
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

    /** What the notice says. It must be true with the screen off as well. */
    private enum class Notice(val title: Int, val detail: Int) {
        Recording(R.string.td_recording, R.string.td_recording_detail),
        Paused(R.string.td_recording_paused, R.string.td_recording_paused_detail),
        Off(R.string.td_recording_off, R.string.td_recording_off_detail),
        NoGps(R.string.td_recording_no_gps, R.string.td_recording_no_gps_detail),
        /** Android started it again, but gives it no places. */
        NeedsRider(R.string.td_recording_stopped, R.string.td_recording_stopped_detail),
    }

    private var gpsLocation: GpsLocation? = null
    private var inFront = false
    private var shown: Notice? = null
    private var silent = false
    private var startedByAndroid = false
    private val main = Handler(Looper.getMainLooper())
    private val silence = Runnable {
        silent = true
        tell()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = this
        if (intent == null) goOn()
        // Android kills the app if a foreground start is not answered, even when nobody needs it any more.
        if (intent?.getBooleanExtra(EXTRA_FOREGROUND, false) == true && !goForeground()) users -= User.DASHBOARD
        if (User.DASHBOARD !in users) leaveForeground()
        if (users.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val gps = gpsLocation ?: GpsLocation(this, ::onPlace, ::tell).also { gpsLocation = it }
        gps.serveSelfAuto(User.SELF_AUTO in users)
        gps.start()
        if (!silent) waitForGps()
        // For the dashboard Android may start it again after it ended the process. Self Auto waits for the rider.
        return if (User.DASHBOARD in users) START_STICKY else START_NOT_STICKY
    }

    /**
     * Android ended the process in the middle of a recording and started this again. The same trip goes on; the way in
     * between is not counted. Newer Android can refuse that, and then only the rider can go on.
     */
    private fun goOn() {
        Trip.load(this)
        if (users.isNotEmpty() || !Recording.canGoOn(this) || Trip.paused) return
        AppLog.i("GpsLocationService: started again by Android during a recording")
        startedByAndroid = true
        users += User.DASHBOARD
        getSystemService(NotificationManager::class.java).cancel(STOPPED_ID)
        val allowed = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (allowed && goForeground()) return
        users -= User.DASHBOARD
        tellInterrupted(this)
    }

    /** A place that is good enough for the trip. */
    internal fun onPlace() {
        startedByAndroid = false
        silent = false
        waitForGps()
        tell()
    }

    private fun waitForGps() {
        main.removeCallbacks(silence)
        main.postDelayed(silence, SILENT_MS)
    }

    private fun notice() = when {
        Trip.paused -> Notice.Paused
        !getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER) -> Notice.Off
        silent -> if (startedByAndroid) Notice.NeedsRider else Notice.NoGps
        else -> Notice.Recording
    }

    /** Only when it changes: a notice is news to the whole phone. */
    private fun tell() {
        if (!inFront) return
        val now = notice()
        if (now == shown) return
        shown = now
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(this, now, true))
    }

    // Swiping the app away ends the recording, so GPS never drains the battery unnoticed.
    override fun onTaskRemoved(rootIntent: Intent?) {
        TourDeckOs.onAppSwipedAway(this)
        release(this, User.DASHBOARD)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Ended by Android and not by us: whoever still holds it asks again, the dashboard as soon as fixes stay away.
        if (users.isNotEmpty()) AppLog.w("GpsLocationService: ended while held by $users")
        if (running === this) running = null
        main.removeCallbacks(silence)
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
            val now = notice()
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, now, true), type)
            shown = now
            inFront = true
            true
        } catch (e: SecurityException) {
            AppLog.e("GpsLocationService: not allowed to run", e)
            false
        } catch (e: IllegalStateException) {
            AppLog.e("GpsLocationService: not allowed from the background", e)
            false
        }
    }

    private fun leaveForeground() {
        inFront = false
        shown = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    companion object {
        private const val EXTRA_FOREGROUND = "foreground"
        private const val CHANNEL = "trip"
        // 1, 2, 42, 43 and 99 belong to Self Auto.
        private const val NOTIFICATION_ID = 5
        private const val STOPPED_ID = 6
        /** A tunnel is no news. After this long without a place the notice stops saying that it records. */
        private const val SILENT_MS = 30_000L

        /** Android starts the recording again within seconds, if it does at all. */
        private const val RESTART_MS = 20_000L

        private fun notification(context: Context, what: Notice, lasting: Boolean): Notification {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(
                CHANNEL, context.getString(R.string.td_recording_channel), NotificationManager.IMPORTANCE_LOW))
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(app.tourdeck.os.R.drawable.os_ic_map)
                .setContentTitle(context.getString(what.title))
                .setContentText(context.getString(what.detail))
                .setContentIntent(PendingIntent.getActivity(context, 0,
                    Routes.intent(context, Destination.Home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(lasting)
                .setAutoCancel(!lasting)
                .setOnlyAlertOnce(true)
                .build()
        }

        private fun tellInterrupted(context: Context) = context.getSystemService(NotificationManager::class.java)
            .notify(STOPPED_ID, notification(context, Notice.NeedsRider, false))

        /**
         * The process is new. If the one before it was recording and Android brings back only another part of the app, the
         * recording itself may not be started from the background. Then the rider at least gets to know.
         */
        fun onProcessStart(context: Context) {
            if (!Recording.canGoOn(context)) return
            Handler(Looper.getMainLooper()).postDelayed({
                if (users.isEmpty() && Recording.canGoOn(context)) tellInterrupted(context)
            }, RESTART_MS)
        }

        private val users = mutableSetOf<User>()
        private var running: GpsLocationService? = null
        /** The dashboard let go of GPS only because nobody needed it. */
        private var resting = false

        fun hold(context: Context, user: User) {
            val intent = Intent(context, GpsLocationService::class.java)
            if (user == User.DASHBOARD) {
                // Android 14 refuses a location service without the permission.
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) return
                resting = false
                context.getSystemService(NotificationManager::class.java).cancel(STOPPED_ID)
                start(user) { ContextCompat.startForegroundService(context, intent.putExtra(EXTRA_FOREGROUND, true)) }
            } else {
                start(user) { context.startService(intent) }
            }
            remember(context)
            AppLog.i("GpsLocationService: held by $users")
        }

        private fun remember(context: Context) =
            Recording.note(context, users.isNotEmpty() && !Trip.paused, User.DASHBOARD in users)

        /**
         * No screen of the app is visible. While the trip is paused nothing is counted, so without a route GPS would only
         * cost battery. Self Auto holds GPS for itself.
         */
        fun onAppHidden(context: Context) {
            if (User.DASHBOARD !in users || !Trip.paused || TourDeckOs.guiding) return
            release(context, User.DASHBOARD)
            resting = true
        }

        fun onAppShown(context: Context) {
            if (resting) hold(context, User.DASHBOARD)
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
        fun onTripChanged(context: Context) {
            remember(context)
            running?.tell()
        }

        fun release(context: Context, user: User) {
            if (!users.remove(user)) return
            remember(context)
            AppLog.i("GpsLocationService: held by $users")
            // Not started yet: onStartCommand sees that nobody is left and stops by itself.
            val service = running ?: return
            if (users.isEmpty()) context.stopService(Intent(context, GpsLocationService::class.java))
            else if (user == User.DASHBOARD) service.leaveForeground()
            else service.gpsLocation?.serveSelfAuto(false)
        }
    }
}
