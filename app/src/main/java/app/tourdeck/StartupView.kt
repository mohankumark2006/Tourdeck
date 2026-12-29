package app.tourdeck

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator

/**
 * The startup screen. It plays the official startup artwork in: the corner lines draw first, then the
 * mark, the name, the tagline and the credit. The artwork is only ever scaled evenly. On a screen wider
 * than the artwork the two corner lines sit in the screen's own corners.
 */
class StartupView(context: Context) : View(context) {

    private val main = load(R.drawable.td_startup_main)
    private val top = load(R.drawable.td_startup_corner_top)
    private val bottom = load(R.drawable.td_startup_corner_bottom)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val from = Rect()
    private val to = RectF()
    private var time = 0f
    private var player: ValueAnimator? = null

    init {
        setBackgroundColor(Color.BLACK)
        contentDescription = context.getString(R.string.td_name)
        setOnClickListener { leave() }
    }

    private fun load(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        player = ValueAnimator.ofFloat(0f, PLAY_MS).apply {
            duration = PLAY_MS.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { time = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                // Still long enough to read, also when the phone has animations turned off.
                override fun onAnimationEnd(animation: Animator) { postDelayed(::leave, HOLD_MS) }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        player?.removeAllListeners()
        player?.cancel()
    }

    private var leaving = false

    private fun leave() {
        if (leaving) return
        leaving = true
        animate().alpha(0f).setDuration(FADE_MS).withEndAction { (parent as? ViewGroup)?.removeView(this) }
    }

    override fun onDraw(canvas: Canvas) {
        val scale = minOf(width / main.width.toFloat(), height / main.height.toFloat())
        val left = (width - main.width * scale) / 2
        val above = (height - main.height * scale) / 2

        val lines = part(0f, 700f)
        paint.alpha = (255 * lines).toInt()
        canvas.save()
        canvas.clipRect(0f, height * (1 - lines), width.toFloat(), height.toFloat())
        to.set(0f, 0f, top.width * scale, top.height * scale)
        canvas.drawBitmap(top, null, to, paint)
        canvas.restore()
        canvas.save()
        canvas.clipRect(0f, height * (1 - lines), width.toFloat(), height.toFloat())
        to.set(width - bottom.width * scale, height - bottom.height * scale, width.toFloat(), height.toFloat())
        canvas.drawBitmap(bottom, null, to, paint)
        canvas.restore()

        // The mark grows into place.
        val mark = part(250f, 700f)
        val grow = 0.92f + 0.08f * mark
        canvas.save()
        canvas.scale(grow, grow, width / 2f, above + MARK_CENTRE * scale)
        band(canvas, 0, NAME_TOP, left, above, scale, mark, 1f)
        canvas.restore()
        // The name wipes in from the left, like the lean of its letters.
        val name = part(750f, 550f)
        band(canvas, NAME_TOP, TAGLINE_TOP, left, above, scale, minOf(1f, name * 2), name)
        band(canvas, TAGLINE_TOP, CREDIT_TOP, left, above, scale, part(1100f, 450f), 1f)
        band(canvas, CREDIT_TOP, main.height, left, above, scale, part(1350f, 450f), 1f)
    }

    /** One horizontal band of the artwork, [shown] of its width, at its own place. */
    private fun band(canvas: Canvas, y1: Int, y2: Int, left: Float, above: Float, scale: Float, alpha: Float, shown: Float) {
        if (alpha <= 0f || shown <= 0f) return
        paint.alpha = (255 * alpha).toInt()
        val right = (main.width * shown).toInt()
        from.set(0, y1, right, y2)
        to.set(left, above + y1 * scale, left + right * scale, above + y2 * scale)
        canvas.drawBitmap(main, from, to, paint)
    }

    /** 0 to 1 over [length] from [start], slowing down at the end. */
    private fun part(start: Float, length: Float): Float {
        val left = 1 - ((time - start) / length).coerceIn(0f, 1f)
        return 1 - left * left * left
    }

    private companion object {
        const val PLAY_MS = 1800f
        const val HOLD_MS = 700L
        const val FADE_MS = 300L

        // Rows of the artwork, in its own pixels, that lie between its parts.
        const val MARK_CENTRE = 340
        const val NAME_TOP = 570
        const val TAGLINE_TOP = 668
        const val CREDIT_TOP = 780
    }
}
