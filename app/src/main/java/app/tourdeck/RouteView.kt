package app.tourdeck

import app.tourdeck.os.R as OsR
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/** The shape of a trip, north up, with numbered stops. */
class RouteView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val line = paint(OsR.color.os_cyan).apply {
        style = Paint.Style.STROKE; strokeWidth = 4 * dp
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val end = paint(OsR.color.os_text)
    private val hole = paint(OsR.color.os_night)
    private val stop = paint(OsR.color.os_warning)
    private val number = paint(OsR.color.os_night).apply {
        textSize = 12 * dp; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }
    private val path = Path()
    private var marks = emptyList<FloatArray>()
    private var first: FloatArray? = null
    private var last: FloatArray? = null

    var route = TripRoute(emptyList(), emptyList())
        set(value) { field = value; layOut(); invalidate() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = layOut()

    private fun layOut() {
        path.reset(); marks = emptyList(); first = null; last = null
        val points = route.points
        val room = 20 * dp
        if (points.isEmpty() || width <= 2 * room || height <= 2 * room) return
        val south = points.minOf { it.lat }; val north = points.maxOf { it.lat }
        val west = points.minOf { it.lon }; val east = points.maxOf { it.lon }
        // A degree of longitude is shorter than one of latitude, by this much.
        val squeeze = cos(Math.toRadians((south + north) / 2))
        val wide = max((east - west) * squeeze, 1e-6); val tall = max(north - south, 1e-6)
        val scale = min((width - 2 * room) / wide, (height - 2 * room) / tall)
        fun at(lat: Double, lon: Double) = floatArrayOf(
            (width / 2 + (lon - (west + east) / 2) * squeeze * scale).toFloat(),
            (height / 2 - (lat - (south + north) / 2) * scale).toFloat())
        for ((i, p) in points.withIndex()) {
            val (x, y) = at(p.lat, p.lon)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        first = at(points.first().lat, points.first().lon)
        last = at(points.last().lat, points.last().lon)
        marks = route.stops.map { at(it.lat, it.lon) }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(path, line)
        first?.let { (x, y) -> canvas.drawCircle(x, y, 8 * dp, end); canvas.drawCircle(x, y, 4 * dp, hole) }
        last?.let { (x, y) -> canvas.drawCircle(x, y, 8 * dp, end) }
        for ((i, mark) in marks.withIndex()) {
            canvas.drawCircle(mark[0], mark[1], 10 * dp, stop)
            canvas.drawText((i + 1).toString(), mark[0], mark[1] + 4 * dp, number)
        }
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = ContextCompat.getColor(context, color) }
}
