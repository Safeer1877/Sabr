package app.sabr.guard

import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.Pause
import app.sabr.core.guard.PauseSchedule
import app.sabr.prayer.PrayerStore
import java.time.Instant
import java.time.ZoneId

/** Whether the user's chosen apps should rest right now. */
class PauseController(
    private val prayers: PrayerStore,
    private val dayUse: DayUseStore,
    private val now: () -> Instant,
) {

    @Volatile
    private var prayedAt: Instant? = null

    fun current(guard: GuardSettings): Pause? {
        val instant = now()
        val zone = ZoneId.systemDefault()
        val calculator = prayers.calculator.value?.takeIf { guard.pauseAtPrayer }
        val times = calculator?.timesAround(instant, zone).orEmpty()
        return PauseSchedule.current(guard, times, instant, zone, prayedAt, dayUse.usedToday)
    }

    /** The user says they have prayed, so their apps are theirs again. Sabr takes them at their word. */
    fun markPrayed(prayer: Pause.Prayer) {
        prayedAt = prayer.at
    }
}
