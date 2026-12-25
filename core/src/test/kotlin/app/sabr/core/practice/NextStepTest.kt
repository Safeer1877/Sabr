package app.sabr.core.practice

import app.sabr.core.journey.DayPart
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class NextStepTest {

    private val friday = LocalDate.of(2026, 3, 6)
    private val times = mapOf(
        PrayerName.FAJR to "05:00",
        PrayerName.SUNRISE to "06:20",
        PrayerName.DHUHR to "12:15",
        PrayerName.ASR to "15:40",
        PrayerName.MAGHRIB to "18:10",
        PrayerName.ISHA to "19:30",
    )

    private fun at(day: LocalDate, time: String): Instant = Instant.parse("${day}T$time:00Z")

    private fun step(time: String, practice: Practice = Practice(), day: LocalDate = friday, hasCity: Boolean = true): Step {
        val prayers = if (hasCity) times.map { (name, begins) -> PrayerTime(name, at(day, begins)) } else emptyList()
        return NextStep(prayers, at(day, time), ZoneOffset.UTC).of(practice)
    }

    private fun Practice.done(edit: PracticeDay.() -> PracticeDay) = change(friday.toEpochDay(), edit)

    @Test
    fun `Home offers what fits the hour and the day`() {
        assertEquals(Step.PRAYER, step("15:50"))
        assertEquals(Step.MORNING, step("08:00"))
        assertEquals(Step.KAHF, step("13:00"))
        assertEquals(Step.EVENING, step("16:30"))
        assertEquals(Step.MOMENT, step("22:00"))
        assertEquals("not a Friday", Step.MOMENT, step("13:00", day = friday.plusDays(1)))
        assertEquals("sunrise is not a prayer", Step.MORNING, step("06:25"))
    }

    @Test
    fun `it works without a city too`() {
        assertEquals(Step.MORNING, step("08:00", hasCity = false))
        assertEquals(Step.EVENING, step("17:00", hasCity = false))
        assertEquals(Step.MOMENT, step("23:00", hasCity = false))
    }

    /** With summer time midday can be after one o'clock. */
    @Test
    fun `the morning adhkar last until midday`() {
        fun isMorning(time: String, noon: String?): Boolean {
            val prayers = listOfNotNull(noon?.let { PrayerTime(PrayerName.DHUHR, at(friday, it)) })
            return NextStep(prayers, at(friday, time), ZoneOffset.UTC).isBeforeMidday
        }
        assertEquals(true, isMorning("13:05", noon = "13:20"))
        assertEquals(false, isMorning("13:20", noon = "13:20"))
        assertEquals(true, isMorning("12:30", noon = null))
        assertEquals(false, isMorning("13:05", noon = null))
    }

    @Test
    fun `what is done is not offered again`() {
        val practice = Practice(pageGoal = 2).done { copy(hadMorning = true, openedKahf = true) }
        assertEquals(Step.PAGES, step("08:00", practice))
        assertEquals(Step.MOMENT, step("08:00", practice.done { copy(pages = 2) }))
    }

    @Test
    fun `what someone never takes up makes room, and comes back when they want it`() {
        var habits = Habits()
        repeat(12) { habits = habits.wake(100L + it).offer(Step.MORNING, DayPart.MORNING, 100L + it) }
        val practice = Practice(habits = habits)
        val saturday = friday.plusDays(1)
        assertEquals(Step.MOMENT, step("08:00", practice, saturday))
        val again = habits.take(Step.MORNING, DayPart.MORNING, 111).wake(112).take(Step.MORNING, DayPart.MORNING, 112)
        assertEquals(Step.MORNING, step("08:00", practice.copy(habits = again), saturday))
    }

    @Test
    fun `nothing changes under the finger on the day it is offered`() {
        val fresh = Habits().wake(5)
        val offered = fresh.offer(Step.PAGES, DayPart.EVENING, 5).offer(Step.PAGES, DayPart.MORNING, 5)
        assertEquals(fresh.weights, offered.weights)
        assertEquals(mapOf(Step.PAGES to Offer(DayPart.EVENING, 5)), offered.offers)
        assertEquals(offered, offered.wake(5))
        assertEquals("what was left counts the next day", -0.3f, offered.wake(6).weights[Step.PAGES to DayPart.EVENING])
        val taken = offered.take(Step.PAGES, DayPart.EVENING, 5)
        assertEquals("taken up today, so not offered to be left", taken, taken.offer(Step.PAGES, DayPart.EVENING, 5))
    }

    @Test
    fun `no habit is stronger than a prayer that has just begun`() {
        var habits = Habits()
        repeat(50) { habits = habits.take(Step.MOMENT, DayPart.AFTERNOON, 1L + it) }
        assertEquals(Step.PRAYER, step("15:45", Practice(habits = habits)))
    }

    @Test
    fun `habits are read back as they were written`() {
        val habits = Habits().wake(5).offer(Step.PAGES, DayPart.EVENING, 5).take(Step.MOMENT, DayPart.LATE_NIGHT, 5)
        val practice = Practice(habits = habits)
        assertEquals(practice, Practice.decode(practice.encode()))
    }

    @Test
    fun `what the user hopes for in the welcome is set up, and comes first`() {
        assertEquals(Practice(), Practice().hopingFor(setOf(Hope.PRAYER)))
        val quran = Practice().hopingFor(setOf(Hope.QURAN))
        assertEquals(1, quran.pageGoal)
        assertEquals("a page instead of the moment", Step.PAGES, step("22:00", quran))
        val both = Practice().hopingFor(Hope.entries.toSet())
        assertEquals("the adhkar have their time", Step.MORNING, step("08:00", both))
        assertEquals(Step.EVENING, step("16:30", both))
        assertEquals("a larger goal stays", 4, Practice(pageGoal = 4).hopingFor(setOf(Hope.QURAN)).pageGoal)
    }
}
