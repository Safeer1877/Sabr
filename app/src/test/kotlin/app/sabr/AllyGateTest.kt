package app.sabr

import app.sabr.core.cooldown.MonotonicInstant
import app.sabr.core.protection.AllyLock
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.ProtectionStateMachine
import app.sabr.core.protection.StoredState
import app.sabr.protection.ProtectionRepository
import app.sabr.protection.StateStore
import app.sabr.ui.AllyGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Without the trusted person's code, nothing weakens except after the 24 hour wait. */
class AllyGateTest {

    private val protection = ProtectionRepository(
        store = MemoryStore(),
        machine = ProtectionStateMachine { MonotonicInstant(0, 1) },
        wallClock = { 0 },
        isDeviceOwner = { false },
        writer = Runnable::run,
        onSaveFailed = { throw it },
    )
    private val current get() = protection.currentProtection().settings

    @Test
    fun onlyTheRightCodeOpensTheGate() = runBlocking {
        withTimeout(TIMEOUT_MILLIS) {
            val decision = CompletableDeferred<Pair<ProtectionSettings, Boolean>>()
            val gate = AllyGate(protection, this) { target, agreed -> decision.complete(target to agreed) }
            val off = current.copy(isOn = false)
            assertFalse("Nobody holds a code yet", gate.holds(off))

            val locked = CompletableDeferred<Unit>()
            gate.createLock(CODE) {
                protection.request(current.copy(allyLock = it))
                locked.complete(Unit)
            }
            locked.await()
            assertTrue(gate.holds(off))
            assertFalse("Strengthening never waits", gate.holds(current.copy(useFamilyResolver = true)))
            assertTrue("Removing the trusted person weakens Sabr", gate.holds(current.copy(allyLock = null)))

            assertTrue(gate.holds(off))
            gate.useCode("WRONGONE")
            gate.isCodeWrong.first { it }
            assertFalse(decision.isCompleted)

            gate.useCode(CODE)
            assertEquals(off to true, decision.await())
        }
    }

    @Test
    fun withoutTheCodeTheWaitIsADay() {
        protection.request(current.copy(allyLock = AllyLock.of(CODE)))
        protection.request(current.copy(isOn = false), allyAgreed = false)
        val pending = requireNotNull(protection.currentProtection().pendingChange)
        assertTrue(current.isOn)
        assertEquals(DAY_MILLIS, pending.session.durationMillis)
    }

    private class MemoryStore : StateStore {
        private var saved: StoredState = StoredState.Missing
        override fun load() = saved
        override fun save(state: ProtectionState) {
            saved = StoredState.Valid(state)
        }
    }

    private companion object {
        const val CODE = "ABCD2345"
        const val TIMEOUT_MILLIS = 20_000L
        const val DAY_MILLIS = 86_400_000L
    }
}
