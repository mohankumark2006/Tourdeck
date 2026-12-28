package app.tourdeck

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
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** Live trip numbers, shared between the recording service and the screens. */
object Trip {
    var speedKmh by mutableIntStateOf(0)
    var metres by mutableFloatStateOf(0f)
    var movingMs by mutableLongStateOf(0L)
    var location by mutableStateOf<Location?>(null)
    var lastFixAt by mutableLongStateOf(0L)

    val averageKmh: Int
        get() = if (movingMs < 10_000) 0 else (metres / (movingMs / 1000f) * 3.6f).roundToInt()

    private fun prefs(context: Context) = context.getSharedPreferences("trip", Context.MODE_PRIVATE)

    fun load(context: Context) {
        metres = prefs(context).getFloat("metres", 0f)
        movingMs = prefs(context).getLong("movingMs", 0L)
    }

    fun save(context: Context) {
        prefs(context).edit().putFloat("metres", metres).putLong("movingMs", movingMs).apply()
    }

    fun reset(context: Context) {
        metres = 0f
        movingMs = 0L
        save(context)
    }
}

/** Keeps GPS recording while the screen is off or another app is in front. */
class TripService : Service() {
    private var anchor: Location? = null
    private var heading = 0f
    private var fixes = 0

    private val listener = LocationListener { here ->
        // Weak fixes would make the distance drift while parked.
        if (here.accuracy > 30f) return@LocationListener
        val now = SystemClock.elapsedRealtime()
        val speed = if (here.hasSpeed()) (here.speed * 3.6f).roundToInt() else 0
        val from = anchor
        if (from == null) {
            anchor = here
        } else if (speed > 3) {
            Trip.metres += from.distanceTo(here)
            // Work out the direction from movement when GPS has none, or only a rough guess.
            val rough = !here.hasBearing() || here.bearingAccuracyDegrees >= 30f
            if (!rough) heading = here.bearing
            else if (from.distanceTo(here) > 5f) heading = from.bearingTo(here)
            here.bearing = heading
            val gap = now - Trip.lastFixAt
            if (gap in 1..10_000) Trip.movingMs += gap
            anchor = here
        }
        Trip.speedKmh = speed
        Trip.location = here
        Trip.lastFixAt = now
        Nav.onLocation(here)
        if (++fixes % 10 == 0) Trip.save(this)
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!canRecord(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        val manager = getSystemService(LocationManager::class.java)
        manager.removeUpdates(listener)
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        return START_NOT_STICKY
    }

    // Swiping the app away ends the recording, so GPS never drains the battery unnoticed.
    override fun onTaskRemoved(rootIntent: Intent?) {
        Nav.stop()
        stopSelf()
    }

    override fun onDestroy() {
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        Trip.save(this)
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("trip", "Trip recording", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "trip")
            .setSmallIcon(R.drawable.ic_map)
            .setContentTitle("Recording your trip")
            .setContentText("Swipe Tourdeck away from recent apps to stop")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        fun canRecord(context: Context) =
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            if (canRecord(context)) {
                context.startForegroundService(Intent(context, TripService::class.java))
            }
        }
    }
}
