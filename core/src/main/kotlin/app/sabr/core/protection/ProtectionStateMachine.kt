package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.cooldown.MonotonicClock

sealed interface ChangeOutcome {
    data class Applied(val state: ProtectionState) : ChangeOutcome
    data class CooldownStarted(val state: ProtectionState) : ChangeOutcome
}

class ProtectionStateMachine(private val clock: MonotonicClock) {

    fun request(current: ProtectionState, target: ProtectionSettings): ChangeOutcome {
        val sanitized = ProtectionPolicy.sanitize(target)
        return if (ProtectionPolicy.weakens(current.settings, sanitized)) {
            val session = Cooldown.start(clock, current.settings.cooldownMinutes)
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
