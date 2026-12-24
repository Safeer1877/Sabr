package app.sabr.core.guard

/**
 * How often the picture check may work. It follows the phone: the longer one check took, the longer the
 * rest after it, so a slow phone is never kept busy and a fast one covers pictures sooner.
 */
object CheckPace {
    private const val RESTS_PER_CHECK = 4L
    private const val SAVING_RESTS_PER_CHECK = 9L
    private const val LONGEST_REST = 2_000L
    private const val SAVING_LONGEST_REST = 4_000L
    private const val SAVING_SHORTEST_REST = 1_000L
    private const val STILL_A_WHILE = 20
    private const val CAREFUL_LOOK = 500L
    private const val CAREFUL_LOOKS = 3
    private val looks = Looks(changing = 1_000, still = 3_000, longStill = 5_000)
    private val savingLooks = Looks(changing = 3_000, still = 5_000, longStill = 8_000)

    /** The least time between two checks, so that checking takes at most a fifth of the time, or a tenth when saving. */
    fun restAfter(costMillis: Long, isSaving: Boolean): Long = if (isSaving) {
        (costMillis * SAVING_RESTS_PER_CHECK).coerceIn(SAVING_SHORTEST_REST, SAVING_LONGEST_REST)
    } else {
        (costMillis * RESTS_PER_CHECK).coerceIn(0, LONGEST_REST)
    }

    /** When to look again if nothing announces a change, as with a video. [stillChecks] found the same pictures. */
    fun nextLook(stillChecks: Int, isSaving: Boolean, isCareful: Boolean = false): Long {
        val delays = if (isSaving) savingLooks else looks
        return when {
            isCareful && !isSaving && stillChecks < CAREFUL_LOOKS -> CAREFUL_LOOK
            stillChecks == 0 -> delays.changing
            stillChecks < STILL_A_WHILE -> delays.still
            else -> delays.longStill
        }
    }

    private class Looks(val changing: Long, val still: Long, val longStill: Long)
}
