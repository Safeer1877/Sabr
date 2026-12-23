package app.sabr.core.guard

/** The image model's answer for one picture. The three always add up to one. */
data class ImageScore(val gore: Float, val explicit: Float, val safe: Float)

/** Turns the model's scores into a decision. Thresholds are measured in docs/IMAGE-SHIELD.md. */
object ShieldPolicy {
    private const val STANDARD_THRESHOLD = 0.80f
    private const val STRICT_THRESHOLD = 0.50f

    fun shouldCover(level: ShieldLevel, score: ImageScore): Boolean = when (level) {
        ShieldLevel.OFF -> false
        ShieldLevel.STANDARD -> score.explicit >= STANDARD_THRESHOLD
        ShieldLevel.STRICT -> score.explicit + score.gore >= STRICT_THRESHOLD
    }
}

data class ScreenRegion(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val area: Long get() = width.toLong() * height

    fun contains(other: ScreenRegion): Boolean =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    fun intersect(other: ScreenRegion): ScreenRegion? {
        val result = ScreenRegion(
            maxOf(left, other.left),
            maxOf(top, other.top),
            minOf(right, other.right),
            minOf(bottom, other.bottom),
        )
        return result.takeIf { it.width > 0 && it.height > 0 }
    }
}

/** Picks which parts of the screen the model should look at. */
object RegionPlanner {
    const val MAX_REGIONS = 12
    private const val COLUMNS = 2
    private const val ROWS = 3
    private const val COVERED_SHARE = 5

    /**
     * Pictures large enough to matter, biggest first and without duplicates. When an app draws its
     * own screen and exposes no pictures, the window is split into tiles instead, so such an app
     * is still checked.
     */
    fun plan(window: ScreenRegion, pictures: List<ScreenRegion>, minimumSide: Int): List<ScreenRegion> {
        val visible = pictures.mapNotNull { it.intersect(window) }
            .filter { it.width >= minimumSide && it.height >= minimumSide }
            .distinct()
            .sortedByDescending { it.area }
        val kept = mutableListOf<ScreenRegion>()
        for (region in visible) {
            if (kept.size == MAX_REGIONS) break
            if (kept.none { it.contains(region) && it.area < region.area * 2 }) kept += region
        }
        val covered = kept.sumOf { it.area }
        return if (covered * COVERED_SHARE >= window.area) kept else (kept + tiles(window)).take(MAX_REGIONS)
    }

    private fun tiles(window: ScreenRegion): List<ScreenRegion> = (0 until ROWS).flatMap { row ->
        (0 until COLUMNS).map { column ->
            ScreenRegion(
                left = window.left + window.width * column / COLUMNS,
                top = window.top + window.height * row / ROWS,
                right = window.left + window.width * (column + 1) / COLUMNS,
                bottom = window.top + window.height * (row + 1) / ROWS,
            )
        }
    }
}
