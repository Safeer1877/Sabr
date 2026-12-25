package app.sabr.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.sabr.system.Problem
import app.sabr.system.SetupStep
import app.sabr.ui.SabrUiState
import kotlinx.coroutines.delay

/**
 * Whether protection that the user turned on does not do what they believe it does (invariant S3). What was
 * only left for later is not among it, and neither is anything while protection is off.
 */
internal val SabrUiState.isBroken: Boolean
    get() = isTampered || settings.isOn && (
        !isFilterReady || SetupStep.GUARD in health.pendingSteps || health.problems.any { it != Problem.BYPASS_APPS }
        )

/** Protection stands still. A short stall mostly ends by itself, so it only counts after a moment. */
@Composable
internal fun rememberIsStalled(state: SabrUiState): Boolean {
    val stands = state.settings.isOn && !state.isProtectionRunning
    var isStalled by remember { mutableStateOf(false) }
    LaunchedEffect(stands) {
        isStalled = false
        if (stands) {
            delay(STALL_GRACE_MILLIS)
            isStalled = true
        }
    }
    return isStalled
}

/** Whether Sabr truly keeps anything away right now. */
@Composable
internal fun rememberIsGuarding(state: SabrUiState): Boolean {
    val isStalled = rememberIsStalled(state)
    return state.settings.isOn && state.isFilterReady && !isStalled
}

/** Whether something in the settings has to be seen by the user. Home says only that, never what it is. */
@Composable
internal fun rememberNeedsUser(state: SabrUiState): Boolean {
    val isStalled = rememberIsStalled(state)
    return state.isBroken || isStalled || state.cooldown?.let { it.isLongWait && it.isComplete } == true
}

private const val STALL_GRACE_MILLIS = 3_000L
