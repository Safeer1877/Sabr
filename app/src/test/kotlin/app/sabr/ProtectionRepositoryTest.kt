package app.sabr

import app.sabr.core.cooldown.MonotonicClock
import app.sabr.core.cooldown.MonotonicInstant
import app.sabr.core.guard.GuardSettings
import app.sabr.core.protection.ChangeOutcome
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.ProtectionStateMachine
import app.sabr.core.protection.StoredState
import app.sabr.protection.ProtectionRepository
import app.sabr.protection.StateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionRepositoryTest {

    private var stored: StoredState = StoredState.Missing
    private val store = object : StateStore {
        override fun load() = stored
        override fun save(state: ProtectionState) {
            stored = StoredState.Valid(state)
        }
    }
    private val clock = MonotonicClock { MonotonicInstant(1_000, 1) }

    private fun repository() = ProtectionRepository(
        store,
        ProtectionStateMachine(clock),
        wallClock = { NOW },
        isDeviceOwner = { false },
        writer = Runnable::run,
        onSaveFailed = { throw it },
    )

    @Test
    fun `the welcome leaves the phone as it is until protection is asked for`() {
        repository().welcome(wasFiltering = false)
        val later = repository()
        assertFalse(later.shouldProtect())
        assertFalse(later.currentProtection().settings.hasBegun)
        later.turnOn()
        assertTrue(later.shouldProtect())
        assertEquals(NOW, later.currentProtection().settings.protectedSinceEpochMillis)
    }

    @Test
    fun `before the welcome ends, and when the settings were lost, the phone is guarded`() {
        assertTrue(repository().shouldProtect())
        repository().welcome(wasFiltering = true)
        assertTrue(repository().shouldProtect())
    }

    @Test
    fun `the welcome never touches settings that are there`() {
        repository().turnOn()
        repository().welcome(wasFiltering = false)
        assertTrue(repository().shouldProtect())
        stored = StoredState.Tampered
        repository().welcome(wasFiltering = false)
        assertTrue(repository().shouldProtect())
        assertEquals(StoredState.Tampered, stored)
    }

    @Test
    fun `what a file from another phone brings does not turn protection on`() {
        val new = repository().apply { welcome(wasFiltering = false) }
        val mine = new.currentProtection().settings
        val outcome = new.request(mine.copy(cooldownMinutes = 15, guard = GuardSettings(hideShortVideos = true)))
        assertTrue(outcome is ChangeOutcome.Applied)
        assertFalse(new.shouldProtect())
        assertFalse(new.currentProtection().settings.hasBegun)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
