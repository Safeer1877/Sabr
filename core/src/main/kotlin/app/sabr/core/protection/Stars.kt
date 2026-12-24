package app.sabr.core.protection

/**
 * One star for every day with focus on. A star that was once earned stays: turning focus off begins a
 * new count of days, but it does not take away what is behind you. [bankedDays] are the days counted
 * up to [bankedUntilEpochMillis], the last time focus was turned off.
 */
data class Stars(val bankedDays: Int = 0, val bankedUntilEpochMillis: Long = 0) {

    fun total(settings: ProtectionSettings, nowEpochMillis: Long): Int =
        if (settings.isOn) bankedDays + newDays(settings.protectedSinceEpochMillis, nowEpochMillis) else bankedDays

    /** The stars after [before] was replaced by [after]. */
    fun afterChange(before: ProtectionSettings, after: ProtectionSettings, nowEpochMillis: Long): Stars {
        val isSameCount = after.isOn && after.protectedSinceEpochMillis == before.protectedSinceEpochMillis
        if (!before.isOn || isSameCount) return this
        return Stars(total(before, nowEpochMillis), nowEpochMillis)
    }

    private fun newDays(sinceEpochMillis: Long, nowEpochMillis: Long): Int {
        val days = Streak.dayNumber(maxOf(sinceEpochMillis, bankedUntilEpochMillis), nowEpochMillis)
        // A day counts from its beginning, but turning focus off and on again must not make a new day of it.
        val isNewDay = bankedDays == 0 || sinceEpochMillis - bankedUntilEpochMillis >= Streak.MILLIS_PER_DAY
        return if (isNewDay) days else days - 1
    }
}

/** The days worth stopping at. */
object Milestones {
    private val EARLY = listOf(7, 21, 40, 70, 100, 150, 200, 300, 365)
    private const val STEP = 100

    /** The milestone reached on [day], or the next one after it. */
    fun nextFrom(day: Int): Int =
        EARLY.firstOrNull { it >= day } ?: ((day + STEP - 1) / STEP * STEP)
}
