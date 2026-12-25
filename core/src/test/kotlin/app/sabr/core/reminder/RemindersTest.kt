package app.sabr.core.reminder

import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.prayer.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class RemindersTest {

    private val zone = ZoneId.of("Asia/Karachi")
    private val lahore = PrayerCalculator(PrayerSettings(City("Lahore", "PK", 31.55, 74.34, "Asia/Karachi")))
    private val noon = Instant.parse("2026-03-10T05:00:00Z")

    private fun plan(settings: ReminderSettings, calculator: PrayerCalculator? = null) =
        ReminderPlan(settings, calculator, zone)

    @Test
    fun `nothing is planned until something is chosen`() {
        assertNull(plan(ReminderSettings()).next(noon))
    }

    @Test
    fun `daily reminders come at the user's own time and again the next day`() {
        val plan = plan(ReminderSettings(daily = mapOf(DailyReminder.MOMENT to 1_230)))
        val first = plan.next(noon)!!
        assertEquals("2026-03-10T20:30", first.at.atZone(zone).toLocalDateTime().toString())
        assertEquals(Duration.ofDays(1), Duration.between(first.at, plan.next(first.at)!!.at))
    }

    @Test
    fun `every prayer wakes Sabr, and an early notice only for a chosen one`() {
        val settings = ReminderSettings(prayers = setOf(PrayerName.ASR), minutesBefore = 10)
        val plan = plan(settings, lahore)
        val day = generateSequence(plan.next(noon)) { plan.next(it.at) }
            .takeWhile { it.at.isBefore(noon.plus(Duration.ofDays(1))) }.toList()
        assertEquals(ReminderSettings.PRAYERS, day.filterIsInstance<Reminder.Prayer>().map { it.name }.toSet())
        val early = day.filterIsInstance<Reminder.BeforePrayer>().single()
        val asr = day.filterIsInstance<Reminder.Prayer>().single { it.name == PrayerName.ASR }
        assertEquals(Duration.ofMinutes(10), Duration.between(early.at, asr.at))
    }

    @Test
    fun `what came due while the phone slept is found once`() {
        val plan = plan(
            ReminderSettings(daily = mapOf(DailyReminder.MOMENT to 720, DailyReminder.EVENING_ADHKAR to 725)),
        )
        val planned = plan.next(noon)!!
        val late = planned.at.plus(Duration.ofMinutes(8))
        assertEquals(2, plan.due(planned.at.minusSeconds(1), late).size)
        assertTrue(plan.due(late, late.plusSeconds(60)).isEmpty())
    }

    @Test
    fun `after three without an answer they rest until Sabr is opened`() {
        val reminder = Reminder.Daily(noon, DailyReminder.MOMENT)
        var courtesy = Courtesy(lastOpened = noon.minus(Duration.ofDays(1)))
        repeat(Courtesy.MOST_UNANSWERED) {
            assertTrue(courtesy.allows(reminder, noon, isDone = false))
            courtesy = courtesy.shown()
        }
        assertFalse(courtesy.allows(reminder, noon, isDone = false))
        assertTrue(Courtesy(noon.minus(Duration.ofHours(2))).allows(reminder, noon, isDone = false))
    }

    @Test
    fun `they stay away when they are not needed`() {
        val reminder = Reminder.Daily(noon, DailyReminder.MOMENT)
        val yesterday = Courtesy(noon.minus(Duration.ofDays(1)))
        assertFalse("done", yesterday.allows(reminder, noon, isDone = true))
        assertFalse("late", yesterday.allows(reminder, noon.plus(Duration.ofHours(3)), isDone = false))
        assertFalse("here", Courtesy(noon.minusSeconds(60)).allows(reminder, noon, isDone = false))
    }

    @Test
    fun `a prayer is not called long after its time`() {
        val prayer = Reminder.Prayer(PrayerTime(PrayerName.DHUHR, noon))
        assertTrue(Courtesy.isInTime(prayer, noon.plus(Duration.ofMinutes(15))))
        assertFalse(Courtesy.isInTime(prayer, noon.plus(Duration.ofMinutes(25))))
        val before = Reminder.BeforePrayer(PrayerTime(PrayerName.DHUHR, noon.plus(Duration.ofMinutes(10))), 10)
        assertFalse(Courtesy.isInTime(before, noon.plus(Duration.ofMinutes(10))))
    }

    @Test
    fun `settings that make no sense are put right`() {
        val odd = ReminderSettings(
            setOf(PrayerName.SUNRISE, PrayerName.ASR),
            7,
            daily = mapOf(DailyReminder.MOMENT to 9_000),
        )
        assertEquals(ReminderSettings(setOf(PrayerName.ASR)), odd.sanitized())
    }
}
