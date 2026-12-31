package app.tourdeck.os

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RenderNode
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import kotlinx.coroutines.android.asCoroutineDispatcher
import android.content.res.Configuration
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Android would do this before the next frame. */
private fun View.lay(width: Int, height: Int) {
    forceLayout()
    (this as ViewGroup).getChildAt(0)?.forceLayout()
    measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
    layout(0, 0, width, height)
}

/** Really draws, on Android 9 (the oldest at hand) and 15. The pictures land in build/cards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], qualifiers = "w900dp-h400dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DrawTest {
    private val screens = mutableListOf<ActivityController<ComponentActivity>>()

    @After fun closeScreens() {
        screens.forEach { it.pause().stop().destroy() }
        screens.clear()
    }

    /** Compose keeps the clock of the first test, which stops with it. So every screen has one of its own. */
    class Frames {
        private val clock = BroadcastFrameClock()
        private var now = 0L
        val context = Handler(Looper.getMainLooper()).asCoroutineDispatcher() + clock

        /** Half a second, at 60 frames a second. */
        fun run() = repeat(30) {
            Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idle()
            now += 16_666_667
            clock.sendFrame(now)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
    }

    class Shown(private val view: ComposeView, val picture: Bitmap, private val frames: Frames) {
        fun nodes(merged: Boolean = true): List<SemanticsNode> =
            (view.getChildAt(0) as RootForTest).semanticsOwner.getAllSemanticsNodes(merged)

        /** By what a screen reader says, or by the text on it. */
        fun node(name: String) = nodes().firstOrNull {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true ||
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == name } == true
        } ?: error("No $name")

        fun texts() = nodes(false).mapNotNull { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: return@mapNotNull null
            val result = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(result)
            text to result.single()
        }

        fun tap(name: String) = node(name).boundsInRoot.center.let { tap(it.x, it.y) }

        /** A real finger, not the action of a screen reader. */
        fun tap(x: Float, y: Float) {
            val at = SystemClock.uptimeMillis()
            listOf(MotionEvent.ACTION_DOWN to 0L, MotionEvent.ACTION_UP to 40L).forEach { (what, later) ->
                val event = MotionEvent.obtain(at, at + later, what, x, y, 0)
                view.dispatchTouchEvent(event)
                event.recycle()
                settle()
            }
        }

        /** As Android does it on a phone: only what changed is recorded again. From Android 10. */
        fun record() {
            val node = RenderNode("screen").apply { setPosition(0, 0, picture.width, picture.height) }
            view.draw(node.beginRecording())
            node.endRecording()
        }

        fun settle() {
            frames.run()
            view.lay(picture.width, picture.height)
        }
    }

    /** As on a phone whose owner has set the text to [scale]. */
    @Composable
    protected fun TextSize(scale: Float, content: @Composable () -> Unit) = CompositionLocalProvider(
        LocalConfiguration provides Configuration(LocalConfiguration.current).apply { fontScale = scale },
        LocalDensity provides Density(LocalDensity.current.density, scale), content = content
    )

    /** hasVisualOverflow is also true for text that is merely narrower than its place. */
    protected fun cut(text: TextLayoutResult) = text.didOverflowHeight || text.isLineEllipsized(text.lineCount - 1)

    protected fun show(name: String, width: Int, height: Int, content: @Composable () -> Unit): Shown {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).also(screens::add).setup().get()
        val frames = Frames()
        val view = ComposeView(activity)
        view.setParentCompositionContext(view.createLifecycleAwareWindowRecomposer(frames.context, activity.lifecycle))
        view.setContent(content)
        activity.setContentView(view, ViewGroup.LayoutParams(width, height))
        frames.run()
        view.lay(width, height)
        repeat(3) { frames.run() }
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val file = File("build/cards/${RuntimeEnvironment.getApiLevel()}-$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Shown(view, picture, frames)
    }

    protected fun draw(name: String, width: Int, height: Int, content: @Composable () -> Unit) =
        show(name, width, height, content).picture

    protected fun count(picture: Bitmap, test: (Int) -> Boolean): Int {
        var n = 0
        for (y in 0 until picture.height step 2) for (x in 0 until picture.width step 2) if (test(picture.getPixel(x, y))) n++
        return n
    }

    protected val cyan = { c: Int -> Color.red(c) < 90 && Color.green(c) > 170 && Color.blue(c) > 190 }
    protected val white = { c: Int -> Color.red(c) > 230 && Color.green(c) > 230 && Color.blue(c) > 230 }
    protected val yellow = { c: Int -> Color.red(c) > 220 && Color.green(c) in 140..230 && Color.blue(c) < 90 }
}
