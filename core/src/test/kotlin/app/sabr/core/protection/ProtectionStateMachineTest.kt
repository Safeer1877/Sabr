package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.cooldown.FakeClock
import app.sabr.core.cooldown.MonotonicInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionStateMachineTest {

    private val clock = FakeClock(MonotonicInstant(10_000, 2))
    private val machine = ProtectionStateMachine(clock)
    private val on = ProtectionSettings.protectedDefaults(0)
    private val protectedState = ProtectionState(on, null)
    private val sevenMinutes = 7 * 60_000L

    @Test
    fun `strengthening is applied instantly`() {
        listOf(
            on.copy(blockSocialApps = true),
            on.copy(useFamilyResolver = true),
            on.copy(hardenedMode = true),
            on.copy(cooldownMinutes = 60),
        ).forEach { target ->
            assertEquals(ChangeOutcome.Applied(ProtectionState(target, null)), machine.request(protectedState, target))
        }
        val off = ProtectionState(on.copy(isOn = false), null)
        assertEquals(ChangeOutcome.Applied(ProtectionState(on, null)), machine.request(off, on))
    }

    @Test
    fun `every weakening waits for the countdown`() {
        val strong = on.copy(
            blockSocialApps = true,
            useFamilyResolver = true,
            hardenedMode = true,
            cooldownMinutes = 30,
        )
        listOf(
            strong.copy(isOn = false),
            strong.copy(blockSocialApps = false),
            strong.copy(useFamilyResolver = false),
            strong.copy(hardenedMode = false),
            strong.copy(cooldownMinutes = 15),
            strong.copy(isOn = false, cooldownMinutes = 60),
        ).forEach { target ->
            val outcome = machine.request(ProtectionState(strong, null), target)
            assertTrue("$target", outcome is ChangeOutcome.CooldownStarted)
            assertEquals(strong, (outcome as ChangeOutcome.CooldownStarted).state.settings)
        }
    }

    @Test
    fun `the countdown uses the current length, not the requested one`() {
        val strong = on.copy(cooldownMinutes = 60)
        val outcome = machine.request(ProtectionState(strong, null), strong.copy(cooldownMinutes = 7))
        val state = (outcome as ChangeOutcome.CooldownStarted).state
        assertEquals(60 * 60_000L, state.pendingChange!!.session.durationMillis)
    }

    @Test
    fun `turning off completes only after the full countdown`() {
        val pending = (machine.request(protectedState, on.copy(isOn = false)) as ChangeOutcome.CooldownStarted).state
        clock.instant = MonotonicInstant(10_000 + sevenMinutes - 1, 2)
        assertEquals(pending, machine.completePending(pending))
        clock.instant = MonotonicInstant(10_000 + sevenMinutes, 2)
        val completed = machine.completePending(pending)
        assertFalse(completed.settings.isOn)
        assertNull(completed.pendingChange)
    }

    @Test
    fun `leaving the screen cancels the countdown`() {
        val pending = (machine.request(protectedState, on.copy(isOn = false)) as ChangeOutcome.CooldownStarted).state
        assertEquals(protectedState, machine.cancelPending(pending))
    }

    @Test
    fun `a reboot during the countdown discards it and stays protected`() {
        val pending = (machine.request(protectedState, on.copy(isOn = false)) as ChangeOutcome.CooldownStarted).state
        clock.instant = MonotonicInstant(10_000 + sevenMinutes * 2, 3)
        assertEquals(CooldownProgress.Invalid, machine.progress(pending))
        assertEquals(protectedState, machine.completePending(pending))
    }

    @Test
    fun `a countdown survives process death through the signed store`() {
        val codec = SignedStateCodec(HmacTestSigner(ByteArray(32) { 3 }))
        val pending = (machine.request(protectedState, on.copy(isOn = false)) as ChangeOutcome.CooldownStarted).state
        val persisted = codec.encode(pending)
        clock.instant = MonotonicInstant(10_000 + sevenMinutes / 2, 2)
        val restored = (codec.decode(persisted) as StoredState.Valid).state
        val progress = machine.progress(restored) as CooldownProgress.Running
        assertEquals(sevenMinutes / 2, progress.remainingMillis)
    }

    @Test
    fun `a stored countdown below the minimum is sanitized`() {
        assertEquals(7, ProtectionPolicy.sanitize(on.copy(cooldownMinutes = 1)).cooldownMinutes)
    }

    @Test
    fun `streak counts the first day as day one`() {
        assertEquals(1, Streak.dayNumber(0, 1_000))
        assertEquals(13, Streak.dayNumber(0, 12 * 86_400_000L + 5))
        assertEquals(1, Streak.dayNumber(10_000, 0))
    }
}
