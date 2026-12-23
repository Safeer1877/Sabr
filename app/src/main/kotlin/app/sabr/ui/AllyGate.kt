package app.sabr.ui

import app.sabr.core.protection.AllyLock
import app.sabr.core.protection.ProtectionPolicy
import app.sabr.core.protection.ProtectionSettings
import app.sabr.protection.ProtectionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Holds a weakening change until the trusted person's code arrives, or the user picks the long wait. */
class AllyGate(
    private val protection: ProtectionRepository,
    private val scope: CoroutineScope,
    private val onDecided: (target: ProtectionSettings, allyAgreed: Boolean) -> Unit,
) {
    private var held: ProtectionSettings? = null
    private val mutableIsCodeWrong = MutableStateFlow(false)
    val isCodeWrong: StateFlow<Boolean> = mutableIsCodeWrong.asStateFlow()

    /** True if [target] must wait at the gate. */
    fun holds(target: ProtectionSettings): Boolean {
        val current = protection.currentProtection().settings
        val mustWait = current.allyLock != null && ProtectionPolicy.weakens(current, ProtectionPolicy.sanitize(target))
        held = target.takeIf { mustWait }
        mutableIsCodeWrong.value = false
        return mustWait
    }

    fun useCode(code: String) {
        val target = held ?: return
        val lock = protection.currentProtection().settings.allyLock ?: return
        scope.launch {
            val isRight = withContext(Dispatchers.Default) { lock.accepts(code) }
            mutableIsCodeWrong.value = !isRight
            if (isRight) onDecided(target, true)
        }
    }

    fun startLongWait() {
        held?.let { onDecided(it, false) }
    }

    /** Hashing is slow on purpose, so it stays off the main thread. */
    fun createLock(code: String, onReady: (AllyLock) -> Unit) {
        scope.launch { onReady(withContext(Dispatchers.Default) { AllyLock.of(code) }) }
    }
}
