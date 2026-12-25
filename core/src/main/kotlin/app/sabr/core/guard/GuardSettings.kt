package app.sabr.core.guard

/** How eagerly the image shield covers pictures. */
enum class ShieldLevel {
    OFF,

    /** Cover a picture when the on-device model is confident it is explicit. */
    STANDARD,

    /** Also cover suggestive pictures, and hide new pictures until they have been checked. */
    STRICT,
}

/** A nightly window in minutes since midnight. It may run past midnight, such as 22:30 to 05:00. */
data class NightWindow(val startMinute: Int, val endMinute: Int) {

    val isValid: Boolean
        get() = startMinute in 0 until MINUTES_PER_DAY && endMinute in 0 until MINUTES_PER_DAY && startMinute != endMinute

    val lengthMinutes: Int get() = (endMinute - startMinute).mod(MINUTES_PER_DAY)

    fun contains(minuteOfDay: Int): Boolean = (minuteOfDay - startMinute).mod(MINUTES_PER_DAY) < lengthMinutes

    /** True when every minute of [other] is also inside this window. */
    fun covers(other: NightWindow): Boolean =
        (other.startMinute - startMinute).mod(MINUTES_PER_DAY) + other.lengthMinutes <= lengthMinutes

    companion object {
        const val MINUTES_PER_DAY = 1_440

        /** From half past ten until half past four. */
        val USUAL = NightWindow(startMinute = 1_350, endMinute = 270)
    }
}

/**
 * What the in-app guard does. It needs Android's accessibility permission, so everything here is
 * off until the user turns it on. It is part of the signed settings: turning anything off waits
 * through the countdown ([weakens]).
 */
data class GuardSettings(
    val hideShortVideos: Boolean = false,
    val checkBrowsers: Boolean = false,
    val shieldLevel: ShieldLevel = ShieldLevel.OFF,
    /** Package names of apps the user finds distracting. */
    val pausedApps: Set<String> = emptySet(),
    val pauseAtPrayer: Boolean = false,
    val night: NightWindow? = null,
    /** Package names of apps whose pictures the user does not want checked. */
    val uncheckedApps: Set<String> = emptySet(),
    /** How many minutes a day [pausedApps] may be open, all together. Null: as long as one likes. */
    val dayMinutes: Int? = null,
    /** Whether Android's own pages on which Sabr can be switched off or removed are closed, see [Door]. */
    val holdsDoor: Boolean = false,
) {
    val isAnythingOn: Boolean
        get() = hideShortVideos || checkBrowsers || shieldLevel != ShieldLevel.OFF ||
            holdsDoor || (pausedApps.isNotEmpty() && (pauseAtPrayer || night != null || dayMinutes != null))

    fun checksPicturesIn(packageName: String): Boolean = shieldLevel != ShieldLevel.OFF && packageName !in uncheckedApps

    /** Whether moving from these settings to [other] gives up any protection. */
    fun weakens(other: GuardSettings): Boolean =
        (hideShortVideos && !other.hideShortVideos) ||
            (checkBrowsers && !other.checkBrowsers) ||
            other.shieldLevel < shieldLevel ||
            (shieldLevel != ShieldLevel.OFF && !uncheckedApps.containsAll(other.uncheckedApps)) ||
            (holdsDoor && !other.holdsDoor) ||
            givesLessRest(other)

    private fun givesLessRest(other: GuardSettings): Boolean =
        !other.pausedApps.containsAll(pausedApps) ||
            (pauseAtPrayer && !other.pauseAtPrayer) ||
            (night != null && other.night?.covers(night) != true) ||
            (dayMinutes != null && (other.dayMinutes == null || other.dayMinutes > dayMinutes))

    fun sanitized(): GuardSettings = copy(
        pausedApps = pausedApps.filterTo(LinkedHashSet(), ::isPackageName),
        night = night?.takeIf(NightWindow::isValid),
        uncheckedApps = uncheckedApps.filterTo(LinkedHashSet(), ::isPackageName),
        dayMinutes = dayMinutes?.coerceIn(DAY_CHOICES.first(), DAY_CHOICES.last()),
    )

    companion object {
        val DAY_CHOICES = listOf(15, 30, 60, 120)
        const val DAY_USUAL = 30

        private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

        fun isPackageName(value: String): Boolean = packagePattern.matches(value)
    }
}
