package app.sabr.core.guard

import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Why the user's distracting apps are resting right now, and until when. */
sealed interface Pause {
    val until: Instant

    data class Prayer(
        val name: PrayerName,
        val at: Instant,
        override val until: Instant,
        val isJumuah: Boolean = false,
    ) : Pause
    data class Night(override val until: Instant) : Pause

    /** The time the user gave these apps for one day is used up. */
    data class DayDone(override val until: Instant) : Pause
}

object PauseSchedule {
    /** Long enough to make wudu and pray, short enough not to resent. */
    val PRAYER_PAUSE: Duration = Duration.ofMinutes(20)

    /**
     * The pause in force at [now], if any. [prayedAt] is the start time of the prayer the user has
     * told Sabr they already prayed; that prayer no longer pauses anything.
     */
    fun current(
        settings: GuardSettings,
        prayers: List<PrayerTime>,
        now: Instant,
        zone: ZoneId,
        prayedAt: Instant? = null,
        usedToday: Duration = Duration.ZERO,
    ): Pause? = prayerPause(settings, prayers, now, prayedAt)
        ?: nightPause(settings.night, now.atZone(zone))
        ?: dayPause(settings.dayMinutes, usedToday, now.atZone(zone))

    private fun dayPause(minutes: Int?, used: Duration, now: ZonedDateTime): Pause? {
        if (minutes == null || used < Duration.ofMinutes(minutes.toLong())) return null
        return Pause.DayDone(now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant())
    }

    private fun prayerPause(settings: GuardSettings, prayers: List<PrayerTime>, now: Instant, prayedAt: Instant?): Pause? {
        if (!settings.pauseAtPrayer) return null
        val current = prayers.filter { it.name.isPrayer }.firstOrNull { prayer ->
            !now.isBefore(prayer.prayedAt) && now.isBefore(prayer.prayedAt + PRAYER_PAUSE)
        }
        return current?.takeIf { it.prayedAt != prayedAt }
            ?.let { Pause.Prayer(it.name, it.prayedAt, it.prayedAt + PRAYER_PAUSE, it.isJumuah) }
    }

    private fun nightPause(window: NightWindow?, now: ZonedDateTime): Pause? {
        val minute = now.hour * MINUTES_PER_HOUR + now.minute
        if (window == null || !window.contains(minute)) return null
        val remaining = (window.endMinute - minute).mod(NightWindow.MINUTES_PER_DAY)
        return Pause.Night(now.withSecond(0).withNano(0).plusMinutes(remaining.toLong()).toInstant())
    }

    private const val MINUTES_PER_HOUR = 60
}
