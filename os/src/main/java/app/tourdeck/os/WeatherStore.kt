package app.tourdeck.os

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The last answer. [point] is rounded, as it was sent. [checkedAt] is when the service last said that this is its
 * newest forecast, [dueAt] when it is worth asking again.
 */
data class KeptWeather(
    val forecast: Forecast, val point: Point, val place: String?, val checkedAt: Long, val dueAt: Long, val stamp: String?,
    val credit: WeatherCredit
)

interface WeatherStore {
    suspend fun read(): KeptWeather?
    suspend fun write(kept: KeptWeather)
    /** The service wants to be left alone until then. Also counts after a restart. */
    suspend fun pause(until: Long)
    suspend fun pausedUntil(): Long
}

/** One small file in the app's own storage, in our own format. It is not in the backup, because it holds a place. */
internal class WeatherFile(private val dir: () -> File) : WeatherStore {
    constructor(context: Context) : this({ context.noBackupFilesDir })

    private val file by lazy { AtomicFile(File(dir(), "weather.json")) }
    private val pause by lazy { AtomicFile(File(dir(), "weather-pause")) }

    override suspend fun read() = withContext(Dispatchers.IO) {
        try {
            unpack(JSONObject(String(file.readFully())))
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            // Damaged, or from another version. It is only a copy; the next answer replaces it.
            null
        }
    }

    override suspend fun write(kept: KeptWeather) = put(file, pack(kept).toString())
    override suspend fun pause(until: Long) = put(pause, until.toString())
    override suspend fun pausedUntil() = withContext(Dispatchers.IO) {
        try { String(pause.readFully()).toLongOrNull() ?: 0 } catch (e: IOException) { 0 }
    }

    /** A full disk costs the copy, not the weather. */
    private suspend fun put(to: AtomicFile, text: String): Unit = withContext(Dispatchers.IO) {
        val out = try { to.startWrite() } catch (e: IOException) { return@withContext }
        try {
            out.write(text.toByteArray())
            to.finishWrite(out)
        } catch (e: IOException) {
            to.failWrite(out)
        }
    }

    private fun pack(kept: KeptWeather) = JSONObject()
        .put("version", VERSION).put("lat", kept.point.lat).put("lng", kept.point.lng).putOpt("place", kept.place)
        .put("checkedAt", kept.checkedAt).put("dueAt", kept.dueAt).putOpt("stamp", kept.stamp)
        .put("credit", JSONArray(listOf(kept.credit.name, kept.credit.licence, kept.credit.link)))
        .put("hours", JSONArray(kept.forecast.hours.map {
            JSONObject().put("at", it.at).put("hours", it.hours).put("celsius", it.celsius).putOpt("sky", it.sky?.name)
                .put("words", it.words).putOpt("feels", it.feels).putOpt("humidity", it.humidity)
                .putOpt("wind", it.wind?.toDouble()).putOpt("from", it.from).putOpt("rainMm", it.rainMm)
                .putOpt("rainChance", it.rainChance).put("thunder", it.thunder)
        }))

    private fun unpack(from: JSONObject): KeptWeather? {
        if (from.getInt("version") != VERSION) return null
        val list = from.getJSONArray("hours")
        val hours = (0 until list.length()).map { i ->
            val hour = list.getJSONObject(i)
            fun real(name: String) = if (hour.has(name)) hour.getDouble(name) else null
            fun whole(name: String) = if (hour.has(name)) hour.getInt(name) else null
            WeatherHour(
                hour.getLong("at"), hour.getInt("hours"), hour.getDouble("celsius"),
                Weather.Sky.entries.firstOrNull { it.name == hour.optString("sky") }, hour.getString("words"),
                real("feels"), whole("humidity"), real("wind")?.toFloat(), whole("from"), real("rainMm"),
                whole("rainChance"), hour.getBoolean("thunder")
            )
        }
        val credit = from.getJSONArray("credit")
        return KeptWeather(
            Forecast(hours), Point(from.getDouble("lat"), from.getDouble("lng")),
            from.optString("place").ifEmpty { null }, from.getLong("checkedAt"), from.getLong("dueAt"),
            from.optString("stamp").ifEmpty { null }, WeatherCredit(credit.getString(0), credit.getString(1), credit.getString(2))
        )
    }

    private companion object { const val VERSION = 1 }
}
