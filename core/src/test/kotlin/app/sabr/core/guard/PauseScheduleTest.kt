package app.sabr.core.guard

import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class PauseScheduleTest {

    private val zone = ZoneId.of("Asia/Karachi")
    private val asr = PrayerTime(PrayerName.ASR, Instant.parse("2026-03-01T11:00:00Z"))
    private val sunrise = PrayerTime(PrayerName.SUNRISE, Instant.parse("2026-03-01T01:40:00Z"))
    private val settings = GuardSettings(pauseAtPrayer = true, night = NightWindow(22 * 60 + 30, 5 * 60))

    @Test
    fun `apps rest for twenty minutes from the prayer time`() {
        assertNull(pauseAt("2026-03-01T10:59:59Z"))
        assertEquals(
            Pause.Prayer(PrayerName.ASR, asr.at, Instant.parse("2026-03-01T11:20:00Z")),
            pauseAt("2026-03-01T11:00:00Z"),
        )
        assertNull(pauseAt("2026-03-01T11:20:00Z"))
    }

    @Test
    fun `saying the prayer is done ends that pause only`() {
        assertNull(pauseAt("2026-03-01T11:05:00Z", prayedAt = asr.at))
        assertTrue(pauseAt("2026-03-01T11:05:00Z", prayedAt = asr.at.minusSeconds(60)) is Pause.Prayer)
    }

    @Test
    fun `sunrise is not a prayer`() = assertNull(pauseAt("2026-03-01T01:45:00Z"))

    @Test
    fun `the night window runs past midnight`() {
        assertEquals(Pause.Night(Instant.parse("2026-03-02T00:00:00Z")), pauseAt("2026-03-01T17:30:00Z"))
        assertEquals(Pause.Night(Instant.parse("2026-03-02T00:00:00Z")), pauseAt("2026-03-01T23:59:59Z"))
        assertNull(pauseAt("2026-03-02T00:00:00Z"))
    }

    @Test
    fun `when the time for a day is used up the apps rest until midnight`() {
        val limited = GuardSettings(dayMinutes = 30)
        val now = Instant.parse("2026-03-01T12:00:00Z")
        fun after(minutes: Long) =
            PauseSchedule.current(limited, emptyList(), now, zone, usedToday = Duration.ofMinutes(minutes))
        assertNull(after(29))
        assertEquals(Pause.DayDone(Instant.parse("2026-03-01T19:00:00Z")), after(30))
    }

    @Test
    fun `covers matches a minute by minute comparison`() {
        val windows = listOf(
            NightWindow(1_320, 300),
            NightWindow(0, 360),
            NightWindow(1_380, 240),
            NightWindow(600, 599),
            NightWindow(300, 1_320),
        )
        for (outer in windows) for (inner in windows) {
            val expected = (0 until NightWindow.MINUTES_PER_DAY).none { inner.contains(it) && !outer.contains(it) }
            if (outer.covers(inner)) assertTrue("$outer $inner", expected)
            if (outer == inner) assertTrue(outer.covers(inner))
        }
        assertFalse(NightWindow(1_380, 240).covers(NightWindow(1_320, 300)))
    }

    private fun pauseAt(now: String, prayedAt: Instant? = null) =
        PauseSchedule.current(settings, listOf(sunrise, asr), Instant.parse(now), zone, prayedAt)
}
