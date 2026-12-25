package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class DayCounterTest {

    private val monday = LocalDate.of(2026, 3, 2)
    private val counter = DayCounter(DayUse(monday, Duration.ofMinutes(10)))

    @Test
    fun `only the time in the apps counts`() {
        counter.onSeen(monday, 1_000)
        counter.onSeen(monday, 6_000)
        counter.onLeft()
        counter.onSeen(monday, 9_000)
        counter.onSeen(monday, 11_000)
        assertEquals(Duration.ofMinutes(10).plusSeconds(7), counter.usedOn(monday))
    }

    @Test
    fun `a phone that slept in between does not count`() {
        counter.onSeen(monday, 1_000)
        counter.onSeen(monday, 3_600_000)
        assertEquals(Duration.ofMinutes(10), counter.usedOn(monday))
    }

    @Test
    fun `a new day begins at nothing, and setting the date back gives no more`() {
        assertEquals(Duration.ZERO, counter.usedOn(monday.plusDays(1)))
        assertEquals(Duration.ofMinutes(10), counter.usedOn(monday.minusDays(1)))
        counter.onSeen(monday.plusDays(1), 1_000)
        counter.onSeen(monday.plusDays(1), 2_000)
        assertEquals(Duration.ofSeconds(1), counter.usedOn(monday.plusDays(1)))
    }
}
