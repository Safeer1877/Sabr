package app.sabr.core.cooldown

data class MonotonicInstant(val elapsedMillis: Long, val bootCount: Int)

fun interface MonotonicClock {
    fun now(): MonotonicInstant
}

data class CooldownSession(val startedAt: MonotonicInstant, val durationMillis: Long) {
    /** A long wait runs in the background instead of holding the user on the countdown screen. */
    val isLongWait: Boolean get() = durationMillis > Cooldown.minutesToMillis(Cooldown.MAXIMUM_MINUTES)
}

sealed interface CooldownProgress {
    data class Running(val remainingMillis: Long, val completedFraction: Float) : CooldownProgress
    data object Complete : CooldownProgress
    data object Invalid : CooldownProgress
}

object Cooldown {
    const val MINIMUM_MINUTES = 7
    const val MAXIMUM_MINUTES = 60

    /** Offered as they are. The user may also choose any other minute between the shortest and the longest. */
    val USUAL_MINUTES: List<Int> = listOf(MINIMUM_MINUTES, 15, 30, MAXIMUM_MINUTES)
    private const val MILLIS_PER_MINUTE = 60_000L

    /** A finished long wait must be used within this time, or it would become an instant off switch. */
    private const val LONG_WAIT_GRACE_MILLIS = 60 * MILLIS_PER_MINUTE

    fun minutesToMillis(minutes: Int): Long = minutes.coerceAtLeast(MINIMUM_MINUTES) * MILLIS_PER_MINUTE

    fun start(clock: MonotonicClock, minutes: Int): CooldownSession =
        CooldownSession(clock.now(), minutesToMillis(minutes))

    fun progress(session: CooldownSession, now: MonotonicInstant): CooldownProgress {
        val elapsed = now.elapsedMillis - session.startedAt.elapsedMillis
        val isSameBoot = now.bootCount == session.startedAt.bootCount
        val isTrustworthy = isSameBoot && elapsed >= 0 && session.durationMillis >= minutesToMillis(MINIMUM_MINUTES)
        val hasLapsed = session.isLongWait && elapsed - LONG_WAIT_GRACE_MILLIS >= session.durationMillis
        return when {
            !isTrustworthy || hasLapsed -> CooldownProgress.Invalid
            elapsed >= session.durationMillis -> CooldownProgress.Complete
            else -> CooldownProgress.Running(
                remainingMillis = session.durationMillis - elapsed,
                completedFraction = elapsed.toFloat() / session.durationMillis,
            )
        }
    }
}
