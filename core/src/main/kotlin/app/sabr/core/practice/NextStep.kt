package app.sabr.core.practice

import app.sabr.core.journey.DayPart
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.pow

/** What Home can offer. [worth] is how much it matters before anything is known about the user. */
enum class Step(val worth: Float) {
    PRAYER(worth = 100f),
    MORNING(worth = 3f),
    EVENING(worth = 3f),
    KAHF(worth = 2.5f),
    PAGES(worth = 2f),
    MOMENT(worth = 1f),
}

/** Something Home offered on [day], which was not taken up yet. */
data class Offer(val part: DayPart, val day: Long)

/**
 * What the user takes up when Home offers it, and what they leave. It decides only which of the good
 * things comes first. It fades, so that nobody is held to how they were, and it is kept on the phone.
 *
 * What was left counts on the next day, so that nothing changes under the user's finger.
 */
data class Habits(
    val weights: Map<Pair<Step, DayPart>, Float> = emptyMap(),
    val offers: Map<Step, Offer> = emptyMap(),
    /** When each step was last taken up. */
    val taken: Map<Step, Long> = emptyMap(),
    /** The day up to which it has faded. */
    val day: Long = 0,
) {
    fun worthOf(step: Step, part: DayPart): Float = step.worth + (weights[step to part] ?: 0f)

    /** A new day: yesterday's offers that were left count now, and everything fades a little. */
    fun wake(today: Long): Habits {
        if (today <= day) return this
        val passed = if (day == 0L) 0 else (today - day).coerceAtMost(LONGEST).toInt()
        val rest = EACH_DAY.pow(passed)
        val faded = weights.mapValues { it.value * rest }
        val left = offers.filterValues { it.day < today }
        return left.entries.fold(
            copy(weights = faded, offers = offers - left.keys, day = today),
        ) { habits, (step, offer) ->
            habits.add(step, offer.part, LEFT)
        }
    }

    fun offer(step: Step, part: DayPart, today: Long): Habits =
        if (step == Step.PRAYER || step in offers || taken[step] == today) {
            this
        } else {
            copy(
                offers = offers + (step to Offer(part, today)),
            )
        }

    fun take(step: Step, part: DayPart, today: Long): Habits =
        copy(offers = offers - step, taken = taken + (step to today)).add(step, part, TAKEN)

    /** The user hopes for this, so it comes first until they show otherwise. */
    fun hope(step: Step): Habits = DayPart.entries.fold(this) { habits, part -> habits.add(step, part, TAKEN) }

    /** This and [other] as one, such as after a change of phones. What was learned here counts more. */
    fun joined(other: Habits): Habits = Habits(
        weights = other.weights + weights,
        offers = offers,
        taken = (other.taken.keys + taken.keys).associateWith { maxOf(other.taken[it] ?: 0, taken[it] ?: 0) },
        day = maxOf(day, other.day),
    )

    private fun add(step: Step, part: DayPart, weight: Float): Habits {
        val key = step to part
        return copy(weights = weights + (key to ((weights[key] ?: 0f) + weight).coerceIn(-STRONGEST, STRONGEST)))
    }

    companion object {
        const val STRONGEST = 2.6f
        private const val TAKEN = 1f
        private const val LEFT = -0.3f
        private const val EACH_DAY = 0.97f
        private const val LONGEST = 365L
    }
}

/** Finds the one thing that fits now: the hour, the day, what is done already, and what the user takes up. */
class NextStep(private val prayers: List<PrayerTime>, private val now: Instant, private val zone: ZoneId) {

    private val local = now.atZone(zone)
    val part: DayPart = DayPart.of(now, zone)

    /** The prayer whose time began just now. */
    val prayer: PrayerTime? = prayers.filter { it.name.isPrayer }
        .lastOrNull { !now.isBefore(it.at) && Duration.between(it.at, now) < JUST_BEGUN }

    fun of(practice: Practice): Step {
        val today = practice.on(local.toLocalDate().toEpochDay())
        val fitting = Step.entries.filter { step ->
            when (step) {
                Step.PRAYER -> prayer != null
                Step.MORNING -> !today.hadMorning && isBetween(PrayerName.FAJR, PrayerName.DHUHR, MORNING_HOURS)
                Step.EVENING -> !today.hadEvening && isBetween(PrayerName.ASR, PrayerName.ISHA, EVENING_HOURS)
                Step.KAHF -> !today.openedKahf && local.dayOfWeek == DayOfWeek.FRIDAY && !isAfter(PrayerName.MAGHRIB)
                Step.PAGES -> practice.pageGoal > 0 && today.pages < practice.pageGoal
                Step.MOMENT -> true
            }
        }
        return fitting.maxBy { practice.habits.worthOf(it, part) }
    }

    /** Whether the morning adhkar are what comes first. */
    val isBeforeMidday: Boolean get() = timeOf(PrayerName.DHUHR)?.let(now::isBefore) ?: (local.hour <= NOON)

    private fun isBetween(from: PrayerName, until: PrayerName, hours: IntRange): Boolean {
        val start = timeOf(from)
        val end = timeOf(until)
        return if (start == null || end == null) local.hour in hours else !now.isBefore(start) && now.isBefore(end)
    }

    private fun isAfter(name: PrayerName): Boolean = timeOf(name)?.let(now::isAfter) ?: (local.hour >= LATE)

    private fun timeOf(name: PrayerName): Instant? =
        prayers.firstOrNull { it.name == name && it.at.atZone(zone).toLocalDate() == local.toLocalDate() }?.at

    private companion object {
        val JUST_BEGUN: Duration = Duration.ofMinutes(20)
        val MORNING_HOURS = 5..11
        val EVENING_HOURS = 16..20
        const val LATE = 18
        const val NOON = 12
    }
}
