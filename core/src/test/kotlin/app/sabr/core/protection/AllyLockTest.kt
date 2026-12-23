package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.cooldown.MonotonicClock
import app.sabr.core.cooldown.MonotonicInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllyLockTest {

    private var now = MonotonicInstant(1_000, 1)
    private val machine = ProtectionStateMachine(MonotonicClock { now })
    private val code = AllyLock.newCode()
    private val locked = ProtectionSettings.protectedDefaults(0).copy(allyLock = AllyLock.of(code))
    private val state = ProtectionState(locked, null)
    private val off = locked.copy(isOn = false)

    @Test
    fun `only the right code opens the lock, however it is typed`() {
        val lock = AllyLock.of(code)
        assertTrue(lock.accepts(code))
        assertTrue(lock.accepts(" " + code.lowercase().replace("-", " ")))
        listOf("", "AAAA-AAAA", code.dropLast(1), code + "A").forEach { assertFalse(it, lock.accepts(it)) }
    }

    @Test
    fun `the same code never stores the same hash twice, and damaged locks do not parse`() {
        val first = AllyLock.of(code)
        assertFalse(first.hash == AllyLock.of(code).hash)
        assertEquals(first, AllyLock.parse(first.salt, first.hash))
        assertNull(AllyLock.parse(first.salt, "short"))
        assertNull(AllyLock.parse("%%", first.hash))
    }

    @Test
    fun `the code gives the normal countdown and no code gives the long wait`() {
        val agreed = machine.request(state, off, allyAgreed = true) as ChangeOutcome.CooldownStarted
        val alone = machine.request(state, off) as ChangeOutcome.CooldownStarted
        assertEquals(locked.cooldownMinutes * MINUTE, agreed.state.pendingChange!!.session.durationMillis)
        assertFalse(agreed.state.pendingChange!!.session.isLongWait)
        assertEquals(DAY, alone.state.pendingChange!!.session.durationMillis)
        assertTrue(alone.state.pendingChange!!.session.isLongWait)
    }

    @Test
    fun `the long wait finishes without the ally so nobody is trapped, and then lapses`() {
        val waiting = (machine.request(state, off) as ChangeOutcome.CooldownStarted).state
        advance(DAY - 1)
        assertTrue(machine.completePending(waiting).settings.isOn)
        advance(1)
        assertEquals(CooldownProgress.Complete, machine.progress(waiting))
        assertFalse(machine.completePending(waiting).settings.isOn)
        advance(60 * MINUTE)
        assertEquals(CooldownProgress.Invalid, machine.progress(waiting))
        assertTrue(machine.completePending(waiting).settings.isOn)
    }

    @Test
    fun `removing or replacing the ally is itself a weakening, and adding one is not`() {
        assertTrue(ProtectionPolicy.weakens(locked, locked.copy(allyLock = null)))
        assertTrue(ProtectionPolicy.weakens(locked, locked.copy(allyLock = AllyLock.of("ABCD-2346"))))
        assertFalse(ProtectionPolicy.weakens(locked.copy(allyLock = null), locked))
    }

    private fun advance(millis: Long) {
        now = now.copy(elapsedMillis = now.elapsedMillis + millis)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE
    }
}
