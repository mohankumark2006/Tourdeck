package app.tourdeck

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.tourdeck.utils.AppLog

/** Beeps when the car goes over the limit the driver picked. Main thread only. */
object SpeedAlert {
    val LIMITS = intArrayOf(0, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120)
    private const val REPEAT_MS = 60_000L
    private const val CALM_KMH = 3

    private var over = false
    private var soundedAt = 0L

    /** 0 means off. */
    fun limit(context: Context) = prefs(context).getInt("speedLimit", 0)

    fun setLimit(context: Context, kmh: Int) {
        prefs(context).edit().putInt("speedLimit", kmh).apply()
        over = false
    }

    fun onSpeed(context: Context, kmh: Int) {
        if (shouldSound(kmh, limit(context), SystemClock.elapsedRealtime())) beep()
    }

    /** Once on crossing the limit, then once a minute. Hovering around the limit must not keep beeping. */
    internal fun shouldSound(kmh: Int, limit: Int, now: Long): Boolean {
        if (limit == 0 || kmh <= limit - CALM_KMH) {
            over = false
            return false
        }
        if (kmh <= limit) return false
        if (over && now - soundedAt < REPEAT_MS) return false
        over = true
        soundedAt = now
        return true
    }

    fun beep() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 800)
        } catch (e: RuntimeException) {
            // Android throws this when every audio track is taken.
            AppLog.e("SpeedAlert: no sound", e)
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tourdeck", Context.MODE_PRIVATE)
}
