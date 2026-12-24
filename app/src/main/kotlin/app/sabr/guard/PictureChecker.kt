package app.sabr.guard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.sabr.core.guard.ImageScore
import app.sabr.core.guard.PictureFinder
import app.sabr.core.guard.RegionPlanner
import app.sabr.core.guard.ScreenPixels
import app.sabr.core.guard.ScreenRegion
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.guard.ShieldPolicy

/** A part of the screen to hide, drawn as a coarse mosaic of what is under it, or plain if null. */
class Cover(val region: ScreenRegion, val mosaic: Bitmap?) {
    fun movedBy(
        dy: Int,
    ): Cover = if (dy == 0) this else Cover(region.copy(top = region.top + dy, bottom = region.bottom + dy), mosaic)
}

/**
 * Decides which regions of a capture to cover. Remembers recent answers, not pictures.
 *
 * [loadSecond] is asked for the second model the first time there is a doubt. It gives null if the model
 * cannot be used; the first one then decides alone.
 */
class PictureChecker(private val first: PictureScorer, private val loadSecond: () -> SecondLook?) : AutoCloseable {

    private val glance = Square(ImageClassifier.SIDE)
    private val closeLook by lazy { Square(SecondClassifier.SIDE) }
    private val second = lazy(LazyThreadSafetyMode.NONE, loadSecond)
    private var screen = IntArray(0)
    private val answers = object : LinkedHashMap<Int, Answer>(REMEMBERED, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Int, Answer>) = size > REMEMBERED
    }

    /** How many pictures were not seen before, so that a model had to work on them. */
    var newPictures = 0
        private set

    /** The pictures that can be seen in [capture], wherever the app draws them. */
    fun find(capture: Capture, minimumSide: Int): List<ScreenRegion> {
        val bitmap = capture.bitmap
        val width = bitmap.width / SHRINK
        val height = bitmap.height / SHRINK
        if (screen.size < width * height) screen = IntArray(width * height)
        val row = IntArray(bitmap.width)
        for (y in 0 until height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y * SHRINK, bitmap.width, 1)
            for (x in 0 until width) screen[y * width + x] = row[x * SHRINK]
        }
        return PictureFinder(ScreenPixels(screen, width, height, SHRINK), minimumSide).find().map {
            ScreenRegion(it.left + capture.left, it.top + capture.top, it.right + capture.left, it.bottom + capture.top)
        }
    }

    /** Calls [onExplicit] for each region to cover, as soon as it is known. */
    fun judge(capture: Capture, regions: List<ScreenRegion>, level: ShieldLevel, onExplicit: (Cover) -> Unit) {
        newPictures = 0
        val window = ScreenRegion(
            capture.left,
            capture.top,
            capture.left + capture.bitmap.width,
            capture.top + capture.bitmap.height,
        )
        for (region in regions) {
            val visible = region.intersect(window) ?: continue
            if (RegionPlanner.views(visible, window).any { isExplicit(capture, it, level) }) {
                glance.draw(capture, visible)
                onExplicit(Cover(region, glance.bitmap.scale(MOSAIC, MOSAIC)))
            }
        }
    }

    override fun close() {
        first.close()
        if (second.isInitialized()) second.value?.close()
    }

    private fun isExplicit(capture: Capture, view: ScreenRegion, level: ShieldLevel): Boolean {
        val pixels = glance.draw(capture, view)
        val answer = answers.getOrPut(pixels.contentHashCode()) {
            newPictures++
            Answer(first.score(pixels))
        }
        return ShieldPolicy.shouldCover(level, answer.first) {
            answer.second ?: second.value?.explicit(closeLook.draw(capture, view))?.also { answer.second = it }
        }
    }

    private class Answer(val first: ImageScore, var second: Float? = null)

    /** A small square that parts of the screen are drawn into, over and over, for a model to look at. */
    private class Square(private val side: Int) {
        val bitmap = createBitmap(side, side)
        private val canvas = Canvas(bitmap)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val pixels = IntArray(side * side)

        fun draw(capture: Capture, view: ScreenRegion): IntArray {
            val source = Rect(
                view.left,
                view.top,
                view.right,
                view.bottom,
            ).apply { offset(-capture.left, -capture.top) }
            canvas.drawBitmap(capture.bitmap, source, Rect(0, 0, side, side), paint)
            bitmap.getPixels(pixels, 0, side, 0, 0, side, side)
            return pixels
        }
    }

    private companion object {
        const val MOSAIC = 6
        const val SHRINK = 2
        const val REMEMBERED = 256
        const val LOAD_FACTOR = 0.75f
    }
}
