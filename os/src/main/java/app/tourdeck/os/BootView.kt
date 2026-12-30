package app.tourdeck.os

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import kotlin.concurrent.thread

/**
 * The boot screen: black, a thin light that uncovers the TD logo, the name, and a line that follows the real
 * startup work. It lies over the dashboard, which gets ready underneath, and never holds that work up.
 *
 * The official artwork is only scaled evenly. Its pictures have a black background and are added as light, so they
 * need no transparency.
 */
@SuppressLint("ViewConstructor")
class BootView(context: Context, private val onGone: () -> Unit) : View(context) {
    private class Art(val mark: Bitmap, val text: Bitmap, val top: Bitmap, val bottom: Bitmap)

    // Off when the user turned animations off on the phone or in Settings.
    private val still = !ValueAnimator.areAnimatorsEnabled() || DeckSettings.reduceMotion.value
    private val timeline = BootTimeline(still)
    private var art: Art? = null
    private var last = 0L
    private var leaving = false

    private val light = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = light }
    private val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; xfermode = light }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val uncovered = Path()
    private val from = Rect()
    private val to = RectF()
    private var scale = 1f
    private var left = 0f
    private var above = 0f

    init {
        setBackgroundColor(Color.BLACK)
        contentDescription = "TOUR DECK"
        setOnClickListener { leave() }
        thread(name = "boot-art") {
            val loaded = Art(
                load(R.drawable.os_boot_mark), load(R.drawable.os_boot_text),
                load(R.drawable.os_boot_corner_top), load(R.drawable.os_boot_corner_bottom)
            )
            post {
                art = loaded
                invalidate()
            }
        }
    }

    private fun load(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })
            .also { it.prepareToDraw() }

    fun done(step: BootStep) = timeline.done(step)

    /** Takes the boot screen away at once, for example when the app leaves the screen. */
    fun remove() {
        leaving = true
        animate().cancel()
        val parent = parent as? ViewGroup ?: return
        parent.removeView(this)
        art = null
        onGone()
    }

    private fun leave() {
        if (leaving) return
        leaving = true
        if (still) post(::remove) else animate().alpha(0f).setDuration(FADE_MS).withEndAction(::remove)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        scale = minOf(w / ART_WIDTH, h / ART_HEIGHT)
        left = (w - ART_WIDTH * scale) / 2
        above = (h - ART_HEIGHT * scale) / 2
        beam.shader = LinearGradient(
            0f, y(MARK_TOP), 0f, y(TEXT_TOP), intArrayOf(Color.TRANSPARENT, CYAN, Color.TRANSPARENT), null,
            Shader.TileMode.CLAMP
        )
    }

    private fun x(art: Float) = left + art * scale
    private fun y(art: Float) = above + art * scale

    override fun onDraw(canvas: Canvas) {
        val art = art ?: return
        val now = SystemClock.uptimeMillis()
        if (last > 0) timeline.advance(now - last)
        last = now

        corners(canvas, art, timeline.part(0, 550))
        logo(canvas, art.mark)
        band(canvas, art.text, TEXT_TOP, 0, NAME_ROWS, timeline.part(480, 350))
        band(canvas, art.text, TEXT_TOP, NAME_ROWS, art.text.height, timeline.part(620, 350))
        line(canvas)

        if (timeline.finished) leave()
        if (!leaving) postInvalidateOnAnimation()
    }

    /** The two light arcs of the artwork, in the screen's own corners. */
    private fun corners(canvas: Canvas, art: Art, shown: Float) {
        picture.alpha = (255 * shown).toInt()
        canvas.save()
        canvas.clipRect(0f, height * (1 - shown), width.toFloat(), height.toFloat())
        to.set(0f, 0f, art.top.width * scale, art.top.height * scale)
        canvas.drawBitmap(art.top, null, to, picture)
        to.set(width - art.bottom.width * scale, height - art.bottom.height * scale, width.toFloat(), height.toFloat())
        canvas.drawBitmap(art.bottom, null, to, picture)
        canvas.restore()
    }

    /** A thin light crosses the screen at the lean of the letters and leaves the logo behind it. */
    private fun logo(canvas: Canvas, mark: Bitmap) {
        val sweep = timeline.part(80, 560)
        if (sweep <= 0f) return
        val lean = (TEXT_TOP - MARK_TOP) * LEAN
        val foot = MARK_LEFT - lean + (mark.width + lean) * sweep
        if (sweep < 1f) {
            uncovered.rewind()
            uncovered.moveTo(0f, y(MARK_TOP))
            uncovered.lineTo(x(foot + lean), y(MARK_TOP))
            uncovered.lineTo(x(foot), y(TEXT_TOP))
            uncovered.lineTo(0f, y(TEXT_TOP))
            uncovered.close()
            canvas.save()
            canvas.clipPath(uncovered)
        }
        band(canvas, mark, MARK_TOP, 0, mark.height, 1f)
        if (sweep >= 1f) return
        canvas.restore()
        val strength = minOf(1f, sweep * 5, (1 - sweep) * 5)
        for ((width, alpha) in BEAMS) {
            beam.strokeWidth = width * scale
            beam.alpha = (alpha * strength).toInt()
            canvas.drawLine(x(foot + lean), y(MARK_TOP), x(foot), y(TEXT_TOP), beam)
        }
    }

    /** Rows [y1] to [y2] of a picture whose top belongs at [top] in the artwork. */
    private fun band(canvas: Canvas, image: Bitmap, top: Float, y1: Int, y2: Int, alpha: Float) {
        if (alpha <= 0f) return
        picture.alpha = (255 * alpha).toInt()
        from.set(0, y1, image.width, y2)
        to.set(x(MARK_LEFT), y(top + y1), x(MARK_LEFT + image.width), y(top + y2))
        canvas.drawBitmap(image, from, to, picture)
    }

    private fun line(canvas: Canvas) {
        val shown = timeline.part(BootTimeline.LINE_START_MS - 100, 200)
        if (shown <= 0f) return
        val y = y(LINE_Y)
        bar.strokeWidth = maxOf(2f, 4 * scale)
        bar.color = CYAN
        bar.alpha = (45 * shown).toInt()
        canvas.drawLine(x(LINE_LEFT), y, x(LINE_RIGHT), y, bar)
        if (timeline.line <= 0f) return
        bar.alpha = (255 * shown).toInt()
        canvas.drawLine(x(LINE_LEFT), y, x(LINE_LEFT + (LINE_RIGHT - LINE_LEFT) * timeline.line), y, bar)
    }

    private companion object {
        const val FADE_MS = 220L
        const val CYAN = 0xFF00F0FF.toInt()

        // Places in the official artwork, in its own pixels.
        const val ART_WIDTH = 1536f
        const val ART_HEIGHT = 1024f
        const val MARK_LEFT = 180f
        const val MARK_TOP = 36f
        const val TEXT_TOP = 570f
        const val NAME_ROWS = 98
        const val LEAN = 0.54f
        const val LINE_LEFT = 388f
        const val LINE_RIGHT = 1160f
        const val LINE_Y = 975f

        // Width and strength: a soft edge and a thin core.
        val BEAMS = listOf(14f to 50, 3f to 255)
    }
}
