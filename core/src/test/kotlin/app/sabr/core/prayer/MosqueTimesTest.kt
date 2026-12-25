package app.sabr.core.prayer

import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.Pause
import app.sabr.core.guard.PauseSchedule
import app.sabr.core.reminder.Reminder
import app.sabr.core.reminder.ReminderPlan
import app.sabr.core.reminder.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class MosqueTimesTest {

    private val zone = ZoneId.of("Asia/Karachi")
    private val friday = LocalDate.of(2026, 1, 9)
    private val lahore = PrayerSettings(City("Lahore", "PK", 31.558, 74.35071, "Asia/Karachi"))
    private val board = MosqueTimes(
        prayers = mapOf(PrayerName.DHUHR to 13 * 60, PrayerName.ASR to 16 * 60 + 15, PrayerName.MAGHRIB to 5),
        jumuah = MosqueTimes.JUMUAH_USUAL,
    )

    @Test
    fun `on friday the day waits for the sermon, on other days for the start of dhuhr`() {
        val jumuah = dhuhr(friday)
        assertTrue(jumuah.isJumuah)
        assertEquals("13:30", clock(jumuah.moment))
        assertEquals("12:11", clock(jumuah.at))
        val saturday = dhuhr(friday.plusDays(1))
        assertFalse(saturday.isJumuah)
        assertEquals("13:00", clock(saturday.mosqueAt!!))
        assertEquals(saturday.at, saturday.moment)
    }

    @Test
    fun `jumu'ah stays next until it is prayed`() {
        val next = PrayerCalculator(lahore.copy(mosque = board)).next(at(friday, "13:10"), zone)
        assertEquals(PrayerName.DHUHR, next?.name)
        assertEquals(PrayerName.ASR, PrayerCalculator(lahore).next(at(friday, "13:10"), zone)?.name)
    }

    @Test
    fun `maghrib is counted from sunset`() {
        val maghrib = times(friday).first { it.name == PrayerName.MAGHRIB }
        assertEquals(Duration.ofMinutes(5), Duration.between(maghrib.at, maghrib.mosqueAt))
    }

    @Test
    fun `a time that the season has overtaken is not shown`() {
        // In June, Hanafi Asr in Lahore begins after five.
        assertNull(times(LocalDate.of(2026, 6, 19)).first { it.name == PrayerName.ASR }.mosqueAt)
        val early = lahore.copy(mosque = MosqueTimes(jumuah = 11 * 60))
        assertNull(PrayerCalculator(early).timesOn(friday).first { it.isJumuah }.mosqueAt)
    }

    @Test
    fun `the early reminder comes before the mosque prays, the call when the time begins`() {
        val settings = ReminderSettings(minutesBefore = 30)
        val plan = ReminderPlan(settings, PrayerCalculator(lahore.copy(mosque = board)), zone)
        val call = plan.next(at(friday, "11:30"))
        assertTrue(call is Reminder.Prayer)
        assertEquals("12:11", clock(call!!.at))
        val early = plan.next(call.at)
        assertTrue(early is Reminder.BeforePrayer)
        assertEquals("13:00", clock(early!!.at))
    }

    @Test
    fun `apps rest while the mosque prays`() {
        val guard = GuardSettings(pauseAtPrayer = true)
        assertNull(PauseSchedule.current(guard, times(friday), at(friday, "12:15"), zone))
        val pause = PauseSchedule.current(guard, times(friday), at(friday, "13:35"), zone) as Pause.Prayer
        assertTrue(pause.isJumuah)
        assertEquals("13:50", clock(pause.until))
    }

    @Test
    fun `where the sun does not set, the nearest place where it does is followed`() {
        val tromso = PrayerSettings(City("Tromsø", "NO", 69.6489, 18.95508, "Europe/Oslo"))
        val calculator = PrayerCalculator(tromso)
        (0L until 365L).map { LocalDate.of(2026, 1, 1).plusDays(it) }.forEach { date ->
            val times = calculator.timesOn(date)
            assertEquals("$date", PrayerName.entries, times.sortedBy { it.at }.map { it.name })
        }
        assertTrue(calculator.isEstimated(LocalDate.of(2026, 6, 21)))
        assertFalse(calculator.isEstimated(LocalDate.of(2026, 3, 21)))
        assertFalse(PrayerCalculator(lahore).isEstimated(friday))
    }

    private fun times(date: LocalDate) = PrayerCalculator(lahore.copy(mosque = board)).timesOn(date)
    private fun dhuhr(date: LocalDate) = times(date).first { it.name == PrayerName.DHUHR }
    private fun at(date: LocalDate, time: String): Instant = date.atTime(LocalTime.parse(time)).atZone(zone).toInstant()
    private fun clock(at: Instant): String = at.atZone(zone).toLocalTime().toString()
}
