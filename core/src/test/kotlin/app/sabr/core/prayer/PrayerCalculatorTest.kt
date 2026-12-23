package app.sabr.core.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PrayerCalculatorTest {

    private val makkah = City("Makkah", "SA", 21.4225, 39.8262, "Asia/Riyadh")
    private val lahore = City("Lahore", "PK", 31.558, 74.35071, "Asia/Karachi")
    private val london = City("London", "GB", 51.50853, -0.12574, "Europe/London")
    private val tromso = City("Tromsø", "NO", 69.6489, 18.95508, "Europe/Oslo")

    @Test
    fun `the qibla matches well known bearings`() {
        assertEquals(118.99, PrayerCalculator(PrayerSettings(london)).qiblaDegrees, 0.5)
        val newYork = City("New York", "US", 40.7128, -74.006, "America/New_York")
        assertEquals(58.48, PrayerCalculator(PrayerSettings(newYork)).qiblaDegrees, 0.5)
    }

    @Test
    fun `every day of the year has six ordered times on the right date`() {
        listOf(makkah, lahore, london).forEach { city ->
            val zone = ZoneId.of(city.timeZone)
            val calculator = PrayerCalculator(PrayerSettings(city))
            (0L until 365L).map { LocalDate.of(2026, 1, 1).plusDays(it) }.forEach { date ->
                val times = calculator.timesOn(date)
                assertEquals("$city $date", PrayerName.entries, times.map { it.name })
                assertEquals("$city $date", times, times.sortedBy { it.at })
                assertEquals("$city $date", date, times[2].at.atZone(zone).toLocalDate())
            }
        }
    }

    @Test
    fun `hanafi asr is later and the mosque adjustment moves one prayer`() {
        val date = LocalDate.of(2026, 5, 1)
        val hanafi = PrayerSettings(lahore)
        assertEquals(AsrRule.HANAFI, hanafi.asrRule)
        val later = time(hanafi, date, PrayerName.ASR)
        assertTrue(later.isAfter(time(hanafi.copy(asrRule = AsrRule.STANDARD), date, PrayerName.ASR)))
        val moved = hanafi.copy(adjustments = mapOf(PrayerName.ASR to -3))
        assertEquals(Duration.ofMinutes(3), Duration.between(time(moved, date, PrayerName.ASR), later))
        assertEquals(time(hanafi, date, PrayerName.ISHA), time(moved, date, PrayerName.ISHA))
    }

    @Test
    fun `umm al qura isha follows maghrib by 90 minutes, and by 120 in ramadan`() {
        listOf(LocalDate.of(2026, 1, 10) to 90L, LocalDate.of(2026, 3, 1) to 120L).forEach { (date, minutes) ->
            val settings = PrayerSettings(makkah)
            val gap = Duration.between(time(settings, date, PrayerName.MAGHRIB), time(settings, date, PrayerName.ISHA))
            assertEquals(minutes, gap.toMinutes())
        }
    }

    @Test
    fun `the next prayer after isha is tomorrow's fajr`() {
        val next = PrayerCalculator(
            PrayerSettings(lahore),
        ).next(Instant.parse("2026-05-01T18:30:00Z"), ZoneId.of("Asia/Karachi"))
        assertEquals(PrayerName.FAJR, next?.name)
        assertEquals(LocalDate.of(2026, 5, 2), next?.at?.atZone(ZoneId.of("Asia/Karachi"))?.toLocalDate())
    }

    @Test
    fun `where the sun does not set there are no wrong times and no crash`() {
        val calculator = PrayerCalculator(PrayerSettings(tromso))
        val times = calculator.timesOn(LocalDate.of(2026, 6, 21))
        assertEquals(times, times.sortedBy { it.at })
        calculator.next(Instant.parse("2026-06-21T12:00:00Z"), ZoneId.of("Europe/Oslo"))
    }

    @Test
    fun `hijri dates follow umm al qura and can be moved a day`() {
        assertEquals(HijriDate(1447, 9, 1), HijriDate.of(LocalDate.of(2026, 2, 18)))
        assertTrue(HijriDate.of(LocalDate.of(2026, 2, 18)).isRamadan)
        assertEquals(HijriDate(1447, 9, 2), HijriDate.of(LocalDate.of(2026, 2, 18), adjustDays = 1))
    }

    private fun time(settings: PrayerSettings, date: LocalDate, name: PrayerName): Instant =
        PrayerCalculator(settings).timesOn(date).first { it.name == name }.at
}
