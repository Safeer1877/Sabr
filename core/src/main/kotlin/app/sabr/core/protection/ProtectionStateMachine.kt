package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.cooldown.MonotonicClock

sealed interface ChangeOutcome {
    data class Applied(val state: ProtectionState) : ChangeOutcome
    data class CooldownStarted(val state: ProtectionState) : ChangeOutcome
}

class ProtectionStateMachine(private val clock: MonotonicClock) {

    /**
     * Applies [target] at once if it does not weaken protection; otherwise starts the wait. With an
     * ally lock set, a weakening without the ally's code ([allyAgreed]) takes the long wait.
     */
    fun request(current: ProtectionState, target: ProtectionSettings, allyAgreed: Boolean = false): ChangeOutcome {
        val sanitized = ProtectionPolicy.sanitize(target)
        return if (ProtectionPolicy.weakens(current.settings, sanitized)) {
            val needsLongWait = current.settings.allyLock != null && !allyAgreed
            val minutes = if (needsLongWait) AllyLock.LONG_WAIT_MINUTES else current.settings.cooldownMinutes
            val session = Cooldown.start(clock, minutes)
            ChangeOutcome.CooldownStarted(ProtectionState(current.settings, PendingChange(sanitized, session)))
        } else {
            ChangeOutcome.Applied(ProtectionState(sanitized, pendingChange = null))
        }
    }

    fun progress(current: ProtectionState): CooldownProgress? =
        current.pendingChange?.let { Cooldown.progress(it.session, clock.now()) }

    fun completePending(current: ProtectionState): ProtectionState {
        val pending = current.pendingChange ?: return current
        return when (Cooldown.progress(pending.session, clock.now())) {
            CooldownProgress.Complete -> ProtectionState(pending.target, pendingChange = null)
            CooldownProgress.Invalid -> current.copy(pendingChange = null)
            is CooldownProgress.Running -> current
        }
    }

    fun cancelPending(current: ProtectionState): ProtectionState = current.copy(pendingChange = null)
}
