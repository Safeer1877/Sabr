package app.sabr.core.reminder

import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** What a prayer reminder sounds like. */
enum class ReminderSound { SILENT, CHIME, ADHAN }

/** The small reminders of the day that have nothing to do with a prayer time. */
enum class DailyReminder(val usualMinute: Int) {
    MORNING_ADHKAR(usualMinute = 430),
    EVENING_ADHKAR(usualMinute = 1_050),
    MOMENT(usualMinute = 1_230),
}

/**
 * What the user wants to be reminded of. Nothing is on until it is chosen. Whether prayers are
 * announced at all is part of the prayer settings; this says which of them, when and with what sound.
 */
data class ReminderSettings(
    val prayers: Set<PrayerName> = PRAYERS,
    /** An extra, always silent notice this many minutes before a prayer. Zero for none. */
    val minutesBefore: Int = 0,
    val sound: ReminderSound = ReminderSound.CHIME,
    /** Which voice calls to prayer, if [sound] is the adhan. */
    val voice: String = "",
    /** Minutes since midnight for every daily reminder that is on. */
    val daily: Map<DailyReminder, Int> = emptyMap(),
) {
    fun sanitized(): ReminderSettings = copy(
        prayers = prayers intersect PRAYERS,
        minutesBefore = minutesBefore.takeIf { it in BEFORE_CHOICES } ?: 0,
        daily = daily.filterValues { it in 0 until MINUTES_PER_DAY },
    )

    companion object {
        val PRAYERS: Set<PrayerName> = PrayerName.entries.filterTo(LinkedHashSet()) { it.isPrayer }
        val BEFORE_CHOICES = listOf(0, 5, 10, 15, 30)
        private const val MINUTES_PER_DAY = 1_440
    }
}

/** One moment at which Sabr wakes up. */
sealed interface Reminder {
    val at: Instant

    data class Prayer(val time: PrayerTime) : Reminder {
        override val at: Instant get() = time.at
        val name: PrayerName get() = time.name
    }

    /** Comes [minutes] before the user's mosque prays, and where that is not known, before the prayer begins. */
    data class BeforePrayer(val time: PrayerTime, val minutes: Int) : Reminder {
        val name: PrayerName get() = time.name
        val prayedAt: Instant get() = time.prayedAt
        override val at: Instant get() = prayedAt.minus(Duration.ofMinutes(minutes.toLong()))
    }

    data class Daily(override val at: Instant, val kind: DailyReminder) : Reminder
}

/** When Sabr wakes up next. Without a [calculator] there is no city yet, and so no prayer time. */
class ReminderPlan(
    private val settings: ReminderSettings,
    private val calculator: PrayerCalculator?,
    private val zone: ZoneId,
) {
    fun next(now: Instant): Reminder? = around(now).firstOrNull { it.at.isAfter(now) }

    /** Everything after [since] up to and including [now]. The phone may wake Sabr later than it asked for. */
    fun due(since: Instant, now: Instant): List<Reminder> =
        around(now).filter { it.at.isAfter(since) && !it.at.isAfter(now) }

    private fun around(now: Instant): List<Reminder> = (prayers(now) + daily(now)).sortedBy { it.at }

    /** Every prayer is in the plan, wanted or not, because the widget moves on with it. */
    private fun prayers(now: Instant): List<Reminder> =
        calculator?.timesAround(now, zone).orEmpty().filter { it.name.isPrayer }.flatMap { time ->
            val before = settings.minutesBefore
            listOfNotNull(
                Reminder.Prayer(time),
                Reminder.BeforePrayer(time, before)
                    .takeIf { before > 0 && time.name in settings.prayers },
            )
        }

    private fun daily(now: Instant): List<Reminder> {
        val today = now.atZone(zone).toLocalDate()
        return settings.daily.flatMap { (kind, minute) ->
            val time = LocalTime.ofSecondOfDay(Duration.ofMinutes(minute.toLong()).seconds)
            (-1L..1L).map { Reminder.Daily(today.plusDays(it).atTime(time).atZone(zone).toInstant(), kind) }
        }
    }
}

/**
 * Keeps the daily reminders from becoming a nuisance. They stay away while the user is already with
 * Sabr or has done what they would remind of, and after three without an answer they rest until the
 * user opens Sabr again by themselves.
 */
data class Courtesy(
    /** When Sabr was last open. */
    val lastOpened: Instant,
    /** Daily reminders shown since then. */
    val unanswered: Int = 0,
) {
    val isResting: Boolean get() = unanswered >= MOST_UNANSWERED

    fun allows(reminder: Reminder.Daily, now: Instant, isDone: Boolean): Boolean {
        val isLate = Duration.between(reminder.at, now) > LATEST_DAILY
        val isWithSabr = Duration.between(lastOpened, now) < JUST_HERE
        return !isResting && !isDone && !isLate && !isWithSabr
    }

    fun shown(): Courtesy = copy(unanswered = unanswered + 1)

    companion object {
        const val MOST_UNANSWERED = 3
        private val JUST_HERE = Duration.ofMinutes(30)
        private val LATEST_DAILY = Duration.ofHours(1)

        /** A call to prayer that comes later than this would mislead. */
        private val LATEST_PRAYER = Duration.ofMinutes(20)

        fun isInTime(prayer: Reminder.Prayer, now: Instant): Boolean = Duration.between(prayer.at, now) <= LATEST_PRAYER

        /** Pointless once the prayer has begun. */
        fun isInTime(before: Reminder.BeforePrayer, now: Instant): Boolean =
            now.isBefore(before.prayedAt)
    }
}
