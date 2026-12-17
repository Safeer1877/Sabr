package app.sabr.core.cooldown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CooldownTest {

    private val sevenMinutes = 7 * 60_000L
    private val session = CooldownSession(MonotonicInstant(1_000_000, 4), sevenMinutes)

    @Test
    fun `runs for the full duration and then completes`() {
        val halfway = Cooldown.progress(session, MonotonicInstant(1_000_000 + sevenMinutes / 2, 4))
        assertTrue(halfway is CooldownProgress.Running)
        assertEquals(sevenMinutes / 2, (halfway as CooldownProgress.Running).remainingMillis)
        assertEquals(
            CooldownProgress.Complete,
            Cooldown.progress(session, MonotonicInstant(1_000_000 + sevenMinutes, 4)),
        )
    }

    @Test
    fun `one millisecond early is still running`() {
        assertTrue(
            Cooldown.progress(session, MonotonicInstant(1_000_000 + sevenMinutes - 1, 4)) is CooldownProgress.Running,
        )
    }

    @Test
    fun `a reboot invalidates the countdown`() {
        assertEquals(
            CooldownProgress.Invalid,
            Cooldown.progress(session, MonotonicInstant(1_000_000 + sevenMinutes * 10, 5)),
        )
    }

    @Test
    fun `a clock that goes backwards invalidates the countdown`() {
        assertEquals(CooldownProgress.Invalid, Cooldown.progress(session, MonotonicInstant(999_999, 4)))
    }

    @Test
    fun `a session shorter than the minimum is never trusted`() {
        val forged = session.copy(durationMillis = 1_000)
        assertEquals(CooldownProgress.Invalid, Cooldown.progress(forged, MonotonicInstant(2_000_000, 4)))
    }

    @Test
    fun `durations below the minimum are raised to seven minutes`() {
        assertEquals(sevenMinutes, Cooldown.minutesToMillis(1))
        assertEquals(15 * 60_000L, Cooldown.minutesToMillis(15))
    }

    @Test
    fun `wall clock changes cannot affect a monotonic countdown`() {
        val clock = FakeClock(MonotonicInstant(50_000, 1))
        val started = Cooldown.start(clock, 7)
        clock.instant = MonotonicInstant(50_000 + 60_000, 1)
        assertTrue(Cooldown.progress(started, clock.now()) is CooldownProgress.Running)
    }
}

class FakeClock(var instant: MonotonicInstant) : MonotonicClock {
    override fun now(): MonotonicInstant = instant
}
