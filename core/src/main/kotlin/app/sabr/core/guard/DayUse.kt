package app.sabr.core.guard

import java.time.Duration
import java.time.LocalDate

/** How long the chosen apps were open today, all of them together. */
data class DayUse(val day: LocalDate, val used: Duration = Duration.ZERO)

/**
 * Adds up the time in the chosen apps from the moments at which Guard sees one of them. Two moments that
 * lie far apart are two visits, and what was between them does not count.
 */
class DayCounter(kept: DayUse) {

    var use: DayUse = kept
        private set

    private var lastSeenAt: Long? = null

    fun onSeen(today: LocalDate, nowMillis: Long) {
        if (today > use.day) use = DayUse(today)
        val gap = lastSeenAt?.let { nowMillis - it } ?: 0
        if (gap in 1..LONGEST_GAP) use = use.copy(used = use.used.plusMillis(gap))
        lastSeenAt = nowMillis
    }

    /** Another app is open, or none. */
    fun onLeft() {
        lastSeenAt = null
    }

    fun usedOn(today: LocalDate): Duration = if (today > use.day) Duration.ZERO else use.used

    private companion object {
        const val LONGEST_GAP = 15_000L
    }
}
