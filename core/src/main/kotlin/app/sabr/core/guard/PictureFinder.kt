package app.sabr.core.guard

/** The pixels of a screen, shrunk by [scale], row by row. Used for one look and then written over. */
class ScreenPixels(val argb: IntArray, val width: Int, val height: Int, val scale: Int)

/**
 * Finds the pictures on a screen by looking at it, for the many apps that do not say where they draw them.
 *
 * It cuts the way a person sees a page: along the lines of one plain colour that lie between things. What
 * cannot be cut any further and is not mostly plain is a picture. Text falls apart into lines and words,
 * too small to matter.
 */
class PictureFinder(private val pixels: ScreenPixels, minimumSide: Int) {

    private val least = (minimumSide / pixels.scale).coerceAtLeast(1)
    private val found = mutableListOf<ScreenRegion>()

    /** Where the pictures are, in the pixels of the real screen, counted from the top left of the picture of it. */
    fun find(): List<ScreenRegion> {
        found.clear()
        cut(ScreenRegion(0, 0, pixels.width, pixels.height), 0)
        val scale = pixels.scale
        return found.map { ScreenRegion(it.left * scale, it.top * scale, it.right * scale, it.bottom * scale) }
    }

    private fun cut(area: ScreenRegion, depth: Int) {
        if (area.width < least || area.height < least) return
        val rows = pieces(area.top, area.bottom) { isPlainRow(area, it) }
            .map { (from, to) -> area.copy(top = from, bottom = to) }
        val parts = rows.flatMap { row ->
            pieces(
                row.left,
                row.right,
            ) { isPlainColumn(row, it) }.map { (from, to) -> row.copy(left = from, right = to) }
        }
        if (parts.singleOrNull() == area || depth == DEEPEST) {
            if (isPicture(area)) found += area
        } else {
            parts.forEach { cut(it, depth + 1) }
        }
    }

    /** The stretches between plain lines that are long enough to hold a picture. */
    private inline fun pieces(start: Int, end: Int, isPlain: (Int) -> Boolean): List<Pair<Int, Int>> {
        val pieces = mutableListOf<Pair<Int, Int>>()
        var from = start
        for (line in start..end) {
            if (line < end && !isPlain(line)) continue
            if (line - from >= least) pieces += from to line
            from = line + 1
        }
        return pieces
    }

    private fun isPlainRow(area: ScreenRegion, y: Int): Boolean {
        val row = y * pixels.width
        return isPlain(area.left, area.right) { pixels.argb[row + it] }
    }

    private fun isPlainColumn(area: ScreenRegion, x: Int): Boolean =
        isPlain(area.top, area.bottom) { pixels.argb[it * pixels.width + x] }

    /** One colour from end to end, apart from a few pixels such as a scroll bar or a rounded corner. */
    private inline fun isPlain(from: Int, to: Int, color: (Int) -> Int): Boolean {
        val expected = color((from + to) / 2)
        var allowed = (to - from) / STRAY_SHARE
        for (at in from until to) {
            if (color(at) != expected && --allowed < 0) return false
        }
        return true
    }

    /** Photos and videos hardly ever repeat a colour exactly. Buttons, bubbles and panels do almost everywhere. */
    private fun isPicture(area: ScreenRegion): Boolean {
        var plain = 0
        var all = 0
        for (y in area.top until area.bottom step SAMPLE_STEP) {
            val row = y * pixels.width
            for (x in area.left + 1 until area.right step SAMPLE_STEP) {
                all++
                if (pixels.argb[row + x] == pixels.argb[row + x - 1]) plain++
            }
        }
        return all > 0 && plain < all * MOSTLY_PLAIN
    }

    private companion object {
        const val DEEPEST = 8
        const val STRAY_SHARE = 50
        const val SAMPLE_STEP = 2
        const val MOSTLY_PLAIN = 0.85f
    }
}
