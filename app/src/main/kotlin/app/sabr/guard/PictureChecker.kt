package app.sabr.guard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.sabr.core.guard.ImageScore
import app.sabr.core.guard.ScreenRegion
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.guard.ShieldPolicy

/** A part of the screen to hide, drawn as a coarse mosaic of what is under it, or plain if null. */
class Cover(val region: ScreenRegion, val mosaic: Bitmap?) {
    fun movedBy(
        dy: Int,
    ): Cover = if (dy == 0) this else Cover(region.copy(top = region.top + dy, bottom = region.bottom + dy), mosaic)
}

/** Decides which regions of a capture to cover. Remembers recent answers, not pictures. */
class PictureChecker(private val scorer: PictureScorer) : AutoCloseable {

    private val scratch = createBitmap(ImageClassifier.SIDE, ImageClassifier.SIDE)
    private val canvas = Canvas(scratch)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pixels = IntArray(ImageClassifier.SIDE * ImageClassifier.SIDE)
    private val recentScores = object : LinkedHashMap<Int, ImageScore>(REMEMBERED, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Int, ImageScore>) = size > REMEMBERED
    }

    fun covers(capture: Capture, regions: List<ScreenRegion>, level: ShieldLevel): List<Cover> = regions.mapNotNull { region ->
        val source = Rect(
            region.left,
            region.top,
            region.right,
            region.bottom,
        ).apply { offset(-capture.left, -capture.top) }
        val isInside = source.intersect(0, 0, capture.bitmap.width, capture.bitmap.height)
        if (isInside && ShieldPolicy.shouldCover(level, score(capture.bitmap, source))) {
            Cover(region, scratch.scale(MOSAIC, MOSAIC))
        } else {
            null
        }
    }

    override fun close() = scorer.close()

    private fun score(bitmap: Bitmap, source: Rect): ImageScore {
        canvas.drawBitmap(bitmap, source, Rect(0, 0, scratch.width, scratch.height), paint)
        scratch.getPixels(pixels, 0, scratch.width, 0, 0, scratch.width, scratch.height)
        return recentScores.getOrPut(pixels.contentHashCode()) { scorer.score(pixels) }
    }

    private companion object {
        const val MOSAIC = 6
        const val REMEMBERED = 128
        const val LOAD_FACTOR = 0.75f
    }
}
