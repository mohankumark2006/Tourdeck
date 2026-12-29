package app.tourdeck

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.tourdeck.os.SpeedUnit
import app.tourdeck.utils.AppLog

/** Beeps when the car goes over the limit the driver picked. Main thread only. */
object SpeedAlert {
    /** Round numbers in either unit. Kept in km/h, so a limit stays the same when the unit changes. */
    fun limits(unit: SpeedUnit) =
        if (unit == SpeedUnit.Kmh) listOf(0) + (30..120 step 10)
        else listOf(0) + (20..75 step 5).map { SpeedUnit.Kmh.of(unit.speed(it)) }

    /** A limit as the rider reads it. */
    fun shown(limit: Int, unit: SpeedUnit = SpeedUnit.current) = unit.of(SpeedUnit.Kmh.speed(limit))

    private const val REPEAT_MS = 60_000L
    private const val CALM = 3

    private var over = false
    private var soundedAt = 0L

    /** 0 means off. */
    fun limit(context: Context) = prefs(context).getInt("speedLimit", 0)

    fun setLimit(context: Context, kmh: Int) {
        prefs(context).edit().putInt("speedLimit", kmh).apply()
        over = false
    }

    /** [speed] in m/s. Compared as the rider reads it: no beep while the dial shows just the limit. */
    fun onSpeed(context: Context, speed: Float) {
        if (shouldSound(SpeedUnit.current.of(speed), shown(limit(context)), SystemClock.elapsedRealtime())) beep()
    }

    /** Once on crossing the limit, then once a minute. Hovering around the limit must not keep beeping. */
    internal fun shouldSound(speed: Int, limit: Int, now: Long): Boolean {
        if (limit == 0 || speed <= limit - CALM) {
            over = false
            return false
        }
        if (speed <= limit) return false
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
