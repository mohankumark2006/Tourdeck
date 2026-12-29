package app.tourdeck.os

import android.app.Activity
import android.location.Location
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Test data. No place, road or time in here is real, and nothing in these tests uses the internet. */
internal class FakeMaps {
    val asked = mutableListOf<String>()
    private val waiting = mutableListOf<CompletableDeferred<MapServices.Answer>>()

    init {
        // The clock of these tests stands still between two questions.
        Routing.budget = RequestBudget(0, 1000)
        MapServices.fetch = { url -> asked += url; CompletableDeferred<MapServices.Answer>().also(waiting::add).await() }
    }

    /** Answers question number [at]. A cancelled one can still be answered, like a slow server would. */
    fun answer(body: String, code: Int = 200, at: Int = waiting.lastIndex) {
        waiting[at].complete(MapServices.Answer(code, body))
        settle()
    }

    fun fail(at: Int = waiting.lastIndex) {
        waiting[at].completeExceptionally(java.net.UnknownHostException("test"))
        settle()
    }

    fun end() {
        MapServices.fetch = MapServices::download
        Routing.budget = RequestBudget()
        Routing.providers = Routing.standard()
    }

    companion object {
        /** Routes are read on a real other thread, so this waits a moment for it. */
        fun settle(ms: Long = 0) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
            repeat(10) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
        }

        fun place(name: String?, lng: Any?, lat: Any?, extra: String = "") =
            """{"properties":{${if (name == null) "" else "\"name\":\"$name\","}"osm_key":"amenity","osm_value":"fuel"$extra},"geometry":{"coordinates":[$lng,$lat]}}"""

        fun places(vararg items: String) = """{"features":[${items.joinToString(",")}]}"""

        private fun step(type: String, modifier: String, name: String, seconds: Int, vararg points: Pair<Double, Double>) =
            """{"duration":$seconds,"name":"$name","maneuver":{"type":"$type","modifier":"$modifier"},
               "geometry":{"coordinates":[${points.joinToString(",") { "[${it.second},${it.first}]" }}]}}"""

        /** From (12.0, 77.0) a kilometre north, then a kilometre east. */
        fun line(via: String = "Test Road", seconds: Int = 60) = """{"legs":[{"summary":"$via","steps":[
            ${step("depart", "straight", "Test Road", seconds, 12.0 to 77.0, 12.009 to 77.0)},
            ${step("turn", "right", "East Road", seconds, 12.009 to 77.0, 12.009 to 77.0092)},
            ${step("arrive", "straight", "", 0, 12.009 to 77.0092)}]}]}"""

        fun routes(vararg lines: String = arrayOf(line())) = """{"code":"Ok","routes":[${lines.joinToString(",")}]}"""

        /** The same line in the words of a Valhalla server. */
        fun trip(toll: Boolean = false, hours: Boolean = false, seconds: Int = 60, east: Double = 77.0092, type: Int = 10): String {
            val shape = pack(listOf(Point(12.0, 77.0), Point(12.009, 77.0), Point(12.009, east))).replace("\\", "\\\\")
            return """{"summary":{"has_toll":$toll,"has_time_restrictions":$hours},"legs":[{"shape":"$shape","maneuvers":[
                {"type":1,"instruction":"Drive north.","begin_shape_index":0,"time":$seconds,"length":1.0,"street_names":["Test Road"]},
                {"type":$type,"instruction":"Turn right onto East Road.","begin_shape_index":1,"time":$seconds,"length":1.0,"street_names":["East Road"]},
                {"type":4,"instruction":"You have arrived.","begin_shape_index":2,"time":0,"length":0}]}]}"""
        }

        fun trips(first: String = trip(), vararg others: String) =
            """{"trip":$first,"alternates":[${others.joinToString(",") { """{"trip":$it}""" }}]}"""

        /** The opposite of what the app does with such a line. */
        fun pack(points: List<Point>) = buildString {
            var lat = 0
            var lng = 0
            fun number(value: Int) {
                var left = if (value < 0) (value shl 1).inv() else value shl 1
                while (left >= 32) { append(((left and 31 or 32) + 63).toChar()); left = left shr 5 }
                append((left + 63).toChar())
            }
            points.forEach {
                val y = Math.round(it.lat * 1e6).toInt()
                val x = Math.round(it.lng * 1e6).toInt()
                number(y - lat); number(x - lng)
                lat = y; lng = x
            }
        }

        val END = Place("Test Palace", "Testville", Point(12.009, 77.0092))

        fun fix(lat: Double, lng: Double, kmh: Float = 36f) = Location("gps").apply {
            latitude = lat; longitude = lng; speed = kmh / 3.6f; accuracy = 5f
        }

        /** Two fixes, because one alone may be a leap away from the test before. */
        fun standAt(lat: Double, lng: Double, kmh: Float = 0f) = repeat(2) { TourDeckOs.onFix(fix(lat, lng, kmh)) }

        fun host(numbers: TripNumbers = TripNumbers(0f, 0, 0, 0.0)) {
            TourDeckOs.host = object : OsHost {
                override fun trip() = numbers
                override fun resetTrip() = Unit
                override fun startDrive() = Unit
                override val selfAutoRunning = false
                override fun onDashboardCreated(activity: Activity) = Unit
                override fun onDashboardResumed() = Unit
                override fun onDashboardStopped() = Unit
                override fun open(activity: Activity, to: Destination) = true
            }
        }
    }
}
