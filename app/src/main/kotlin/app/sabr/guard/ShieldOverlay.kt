package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.core.content.getSystemService
import app.sabr.core.guard.ScreenRegion

/** Draws covers over pictures. Touches pass straight through, so the app underneath keeps working. */
class ShieldOverlay(private val service: AccessibilityService) {

    private val windows = service.getSystemService<WindowManager>()
    private var view: CoverView? = null

    /** What is covered now. Changed on the main thread and read from any. */
    @Volatile
    var covers: List<Cover> = emptyList()
        private set

    fun show(covers: List<Cover>) {
        if (covers.isEmpty()) return clear()
        val shown = view ?: CoverView(service).also { created ->
            if (runCatching { windows?.addView(created, fullScreen()) }.isFailure) return
            view = created
        }
        this.covers = covers
        shown.covers = covers
    }

    /** Puts [cover] on top at once, in place of a cover of the same region. */
    fun add(cover: Cover) = show(covers.filter { it.region != cover.region } + cover)

    /** Moves the covers with the content, so a cover stays on its picture until the next check. */
    fun scrollBy(deltaY: Int) {
        val shown = view ?: return
        covers = covers.map { it.movedBy(-deltaY) }
        shown.covers = covers
    }

    fun clear() {
        view?.let { runCatching { windows?.removeViewImmediate(it) } }
        view = null
        covers = emptyList()
    }

    private fun fullScreen() = LayoutParams(
        LayoutParams.MATCH_PARENT,
        LayoutParams.MATCH_PARENT,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    @SuppressLint("ViewConstructor")
    private class CoverView(context: Context) : View(context) {
        var covers: List<Cover> = emptyList()
            set(value) {
                field = value
                invalidate()
            }
        private val origin = IntArray(2)
        private val target = RectF()
        private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        private val plain = Paint().apply { color = PLAIN }

        override fun onDraw(canvas: Canvas) {
            getLocationOnScreen(origin)
            for (cover in covers) {
                target.set(cover.region.on(origin))
                canvas.drawRect(target, plain)
                cover.mosaic?.let { canvas.drawBitmap(it, null, target, smooth) }
            }
        }

        private fun ScreenRegion.on(origin: IntArray) = RectF(
            (left - origin[0]).toFloat(),
            (top - origin[1]).toFloat(),
            (right - origin[0]).toFloat(),
            (bottom - origin[1]).toFloat(),
        )
    }

    private companion object {
        val PLAIN = Color.rgb(38, 40, 46)
    }
}
