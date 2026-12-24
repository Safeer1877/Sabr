package app.sabr.core.guard

/** The image model's answer for one picture. The three always add up to one. */
data class ImageScore(val gore: Float, val explicit: Float, val safe: Float)

/**
 * Turns the models' scores into a decision. Thresholds are measured in docs/IMAGE-SHIELD.md.
 *
 * The first model looks at every picture. Where it is certain, its word counts. Where it only has a doubt,
 * a second and larger model is asked, and if that one sees something too, the picture is covered. The two
 * are rarely wrong about the same picture, so together they can act on much weaker signs than one alone.
 */
object ShieldPolicy {
    private const val ALONE = 0.80f

    /** [askSecond] gives the second model's answer, how likely the picture is explicit, or null if it is not there. */
    fun shouldCover(level: ShieldLevel, first: ImageScore, askSecond: () -> Float?): Boolean {
        val rule = when (level) {
            ShieldLevel.OFF -> return false
            ShieldLevel.STANDARD -> standard
            ShieldLevel.STRICT -> strict
        }
        return when {
            first.explicit >= rule.certain || rule.coversGore && first.explicit + first.gore >= rule.certain -> true
            first.explicit < rule.doubt -> false
            else -> askSecond()?.let { it >= rule.agreed } ?: (first.explicit >= ALONE)
        }
    }

    private class Rule(val certain: Float, val doubt: Float, val agreed: Float, val coversGore: Boolean)

    private val standard = Rule(certain = 0.90f, doubt = 0.10f, agreed = 0.50f, coversGore = false)
    private val strict = Rule(certain = 0.50f, doubt = 0.05f, agreed = 0.30f, coversGore = true)
}

/**
 * Where one explicit picture is, more tend to follow. After a find Sabr is careful for a while: it judges
 * as strictly as it can and looks more often. Everyone else keeps the calm rules.
 */
class Alertness {
    private var until = Long.MIN_VALUE

    fun onFound(nowMillis: Long) {
        until = nowMillis + CAREFUL_FOR
    }

    fun isHigh(nowMillis: Long): Boolean = nowMillis < until

    fun level(chosen: ShieldLevel, nowMillis: Long): ShieldLevel =
        if (chosen == ShieldLevel.STANDARD && isHigh(nowMillis)) ShieldLevel.STRICT else chosen

    private companion object {
        const val CAREFUL_FOR = 60_000L
    }
}

data class ScreenRegion(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val area: Long get() = width.toLong() * height

    fun contains(other: ScreenRegion): Boolean =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    /** How much of both together they share, from 0 to 1. */
    fun overlapWith(other: ScreenRegion): Float {
        val shared = intersect(other)?.area ?: return 0f
        return shared.toFloat() / (area + other.area - shared)
    }

    /** How much of [other] lies inside this one, from 0 to 1. */
    fun shareOf(other: ScreenRegion): Float = (intersect(other)?.area ?: 0L).toFloat() / other.area.coerceAtLeast(1)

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
    const val MAX_REGIONS = 16
    private const val COLUMNS = 2
    private const val ROWS = 3
    private const val COVERED_SHARE = 5
    private const val SAME = 0.6f
    private const val TALL = 1.4f
    private const val VERY_TALL = 0.8f
    private const val MAX_SQUARES = 3
    private const val LARGE_SHARE = 0.4f
    private const val NEARLY_ALL = 0.9f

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

    /**
     * What the app said and what was [seen] on the screen, together. A picture that was seen has exact
     * edges, so it takes the place of one the app named at the same spot. Pictures that touch look like a
     * single one; there the app knows better, and a harmless picture is not covered because of its neighbour.
     */
    fun combine(named: List<ScreenRegion>, seen: List<ScreenRegion>, minimumSide: Int): List<ScreenRegion> {
        // Only as long as every part is sure to be looked at itself.
        val canSplit = named.size + seen.size <= MAX_REGIONS
        val single = seen.filterNot { canSplit && isMadeOf(it, named, minimumSide) }
        return single + named.filter { region -> single.none { it.overlapWith(region) >= SAME } }
    }

    /**
     * The [regions] that are not hidden yet. Asking about Sabr's own [covers] says nothing about what is under
     * them, and covering them anew would change the screen, and so the next answer, again and again.
     */
    fun open(regions: List<ScreenRegion>, covers: List<ScreenRegion>): List<ScreenRegion> =
        regions.filter { region -> covers.none { it.shareOf(region) >= NEARLY_ALL } }

    /** Whether at least two of the [named] pictures lie side by side in [seen] and fill it. */
    private fun isMadeOf(seen: ScreenRegion, named: List<ScreenRegion>, minimumSide: Int): Boolean {
        val parts = mutableListOf<ScreenRegion>()
        for (part in named) {
            val isPart = part.width >= minimumSide && part.height >= minimumSide &&
                seen.shareOf(part) >= NEARLY_ALL && seen.overlapWith(part) < SAME
            if (isPart && parts.none { it.intersect(part) != null }) parts += part
        }
        return parts.size > 1 && parts.sumOf { it.area } >= seen.area * NEARLY_ALL
    }

    /**
     * The parts of a picture that are looked at: all of it, and if it is large and far from square also squares
     * along its long side. The model sees every part as a small square, so in a tall video squeezed into one
     * square people become too narrow to recognise.
     */
    fun views(picture: ScreenRegion, window: ScreenRegion): List<ScreenRegion> {
        val short = minOf(picture.width, picture.height)
        val spare = maxOf(picture.width, picture.height) - short
        if (short < window.width * LARGE_SHARE || spare < short * (TALL - 1)) return listOf(picture)
        val count = if (spare < short * VERY_TALL) 2 else MAX_SQUARES
        return listOf(picture) + (0 until count).map { step ->
            val offset = spare * step / (count - 1)
            if (picture.width > picture.height) {
                picture.copy(left = picture.left + offset, right = picture.left + offset + short)
            } else {
                picture.copy(top = picture.top + offset, bottom = picture.top + offset + short)
            }
        }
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
