package app.sabr.core.guard

/**
 * Keeps a cover until its place has been found harmless twice in a row. In a video one harmless moment says
 * little, and a cover that comes and goes shows what it should hide.
 */
class Lingering {
    private val calm = mutableMapOf<ScreenRegion, Int>()

    /**
     * Which of the [covered] places stay covered although they were [judged] again and are not among the
     * [explicit] ones. A place that is not on the screen any more is let go.
     */
    fun keep(
        covered: List<ScreenRegion>,
        judged: List<ScreenRegion>,
        explicit: List<ScreenRegion>,
    ): List<ScreenRegion> {
        val open = covered.filter { place -> explicit.none { it.overlapWith(place) >= SAME } }
        val counts = open.filter { place -> judged.any { it.overlapWith(place) >= SAME } }
            .associateWith { (calm[it] ?: 0) + 1 }
            .filterValues { it < ENOUGH }
        calm.clear()
        calm.putAll(counts)
        return counts.keys.toList()
    }

    fun clear() = calm.clear()

    private companion object {
        const val SAME = 0.6f
        const val ENOUGH = 2
    }
}
