package app.sabr.protection

import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.protection.ChangeOutcome
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.ProtectionStateMachine
import app.sabr.core.protection.StoredState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

class ProtectionRepository(
    private val store: StateStore,
    private val machine: ProtectionStateMachine,
    private val wallClock: () -> Long,
    private val isDeviceOwner: () -> Boolean,
    private val writer: Executor,
    private val onSaveFailed: (Throwable) -> Unit,
    private val onReplaced: (before: ProtectionSettings, after: ProtectionSettings) -> Unit = { _, _ -> },
) {
    private val mutableState = MutableStateFlow(store.load())
    val state: StateFlow<StoredState> = mutableState.asStateFlow()

    /** Frozen, so an unverifiable state does not restart the streak on every redraw. */
    private val unverifiedSinceEpochMillis = wallClock()

    fun currentProtection(): ProtectionState = when (val stored = mutableState.value) {
        is StoredState.Valid -> stored.state
        StoredState.Missing -> ProtectionState(ProtectionSettings.protectedDefaults(wallClock()), null)
        StoredState.Tampered -> ProtectionState(
            ProtectionSettings.fullyProtected(unverifiedSinceEpochMillis, isDeviceOwner()),
            null,
        )
    }

    fun shouldProtect(): Boolean = currentProtection().settings.isOn

    @Synchronized
    fun turnOn() {
        val settings = currentProtection().settings.copy(isOn = true, protectedSinceEpochMillis = wallClock())
        persist(ProtectionState(settings, null))
    }

    /**
     * The end of the welcome. Nobody asked for protection yet, so it has not begun. If Sabr [wasFiltering]
     * already, only its settings were lost, and the phone stays guarded.
     */
    @Synchronized
    fun welcome(wasFiltering: Boolean) {
        if (mutableState.value != StoredState.Missing) return
        if (wasFiltering) turnOn() else persist(ProtectionState(ProtectionSettings.notBegun(), null))
    }

    @Synchronized
    fun request(target: ProtectionSettings, allyAgreed: Boolean = false): ChangeOutcome {
        val current = currentProtection()
        val outcome = machine.request(current, target, allyAgreed)
        persist(
            when (outcome) {
                is ChangeOutcome.Applied -> outcome.state
                is ChangeOutcome.CooldownStarted -> outcome.state
            },
        )
        return outcome
    }

    fun progress(): CooldownProgress? = machine.progress(currentProtection())

    @Synchronized
    fun completePending(): ProtectionState = machine.completePending(currentProtection()).also(::persist)

    @Synchronized
    fun cancelPending() {
        val current = currentProtection()
        if (current.pendingChange != null) persist(machine.cancelPending(current))
    }

    private fun persist(state: ProtectionState) {
        (mutableState.value as? StoredState.Valid)?.let { onReplaced(it.state.settings, state.settings) }
        mutableState.value = StoredState.Valid(state)
        writer.execute { runCatching { store.save(state) }.onFailure(onSaveFailed) }
    }
}
