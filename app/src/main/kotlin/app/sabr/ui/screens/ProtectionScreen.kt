package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.guard.GuardSettings
import app.sabr.system.Problem
import app.sabr.system.SetupStep
import app.sabr.ui.CooldownUi
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.HoldAction
import app.sabr.ui.design.HoldToTurnOff
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop
import app.sabr.ui.window.stageShare

class ProtectionActions(
    val onGuard: (GuardSettings) -> Unit = {},
    val onTurnOn: () -> Unit = {},
    val onTurnOff: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onCancelChange: () -> Unit = {},
    val onNavigate: (Destination) -> Unit = {},
    val onBack: () -> Unit = {},
)

/**
 * Everything about protection in one place: whether it is on, what needs the user, what it keeps away, how
 * firm it stands, and at the very end the way to turn it off.
 */
@Composable
fun ProtectionScreen(state: SabrUiState, actions: ProtectionActions, suggestion: @Composable () -> Unit = {}) {
    val isOn = state.settings.isOn
    BackHandler(onBack = actions.onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.protection_title), actions.onBack)
        StageSpace(above = safeTop() + HEADER.dp, share = stageShare() - LOWER)
        Status(state)
        if (!isOn) {
            PrimaryButton(
                stringResource(R.string.home_turn_on),
                actions.onTurnOn,
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                    .testTag(TestTags.PROTECTION_TURN_ON),
            )
        }
        ProtectionNotices(state, actions)
        if (isOn) suggestion()
        Websites(state.blockedToday)
        GuardSwitches(state, actions.onGuard, actions.onNavigate)
        SettingRow(
            title = stringResource(R.string.section_strength),
            detail = stringResource(R.string.protection_strength_detail),
            onClick = { actions.onNavigate(Destination.STRENGTH) },
            trailing = { Chevron() },
            modifier = Modifier.testTag(TestTags.STRENGTH_OPEN),
        )
        Paragraph(stringResource(R.string.guard_limits), Modifier.padding(top = Spacing.md))
        if (isOn) TurnOff(actions.onTurnOff)
    }
}

@Composable
private fun Status(state: SabrUiState) {
    val layers = state.guardLayers()
    val lit = stringResource(R.string.guard_layers, layers.count { it }, layers.size)
    val (title, detail) = when {
        !state.isFilterReady -> stringResource(R.string.home_status_error) to lit
        !state.settings.isOn -> stringResource(R.string.home_status_off) to stringResource(R.string.home_off_detail)
        else -> pluralStringResource(R.plurals.protection_days, state.dayNumber, state.dayNumber) to
            stringResource(R.string.home_days_detail, lit, stringResource(R.string.guard_layers_detail))
    }
    UnderStage(title, detail, Modifier.padding(bottom = Spacing.md).testTag(TestTags.PROTECTION_STATUS))
}

@Composable
private fun Websites(blockedToday: Int) {
    val detail = stringResource(R.string.guard_websites_detail)
    val today = pluralStringResource(R.plurals.home_blocked_today, blockedToday, blockedToday)
    SettingRow(stringResource(R.string.guard_websites), if (blockedToday == 0) detail else "$detail\n$today")
}

/** What keeps protection from working, each with the one thing that helps. */
@Composable
private fun ProtectionNotices(state: SabrUiState, actions: ProtectionActions) {
    val wide = Modifier.fillMaxWidth()
    val isOn = state.settings.isOn
    val steps = state.health.pendingSteps.size
    Column {
        AnimatedVisibility(
            visible = rememberIsStalled(state),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Notice(stringResource(R.string.home_not_running)) {
                PrimaryButton(stringResource(R.string.home_restart), actions.onRestart, wide)
            }
        }
        state.cooldown?.takeIf { it.isLongWait }?.let { WaitingChange(it, actions) }
        if (!state.isFilterReady) Notice(stringResource(R.string.home_status_error_detail))
        if (state.isTampered) Notice(stringResource(R.string.home_status_tampered))
        if (isOn && SetupStep.GUARD in state.health.pendingSteps) {
            Notice(stringResource(R.string.guard_needs_permission)) {
                PrimaryButton(
                    stringResource(R.string.setup_continue),
                    { actions.onNavigate(Destination.GUARD_SETUP) },
                    wide,
                )
            }
        } else if (isOn && steps > 0) {
            Notice(
                pluralStringResource(R.plurals.setup_steps_left, steps, steps),
                onClick = { actions.onNavigate(Destination.SETUP) },
            )
        }
    }
    if (isOn || Problem.LOCKDOWN in state.health.problems) ProblemsSection(state.health)
}

/** A weakening change that is waiting out its 24 hours, always one tap from being cancelled. */
@Composable
private fun WaitingChange(cooldown: CooldownUi, actions: ProtectionActions) {
    val hours = (cooldown.remainingMillis / MILLIS_PER_HOUR).toInt() + 1
    Notice(
        text = if (cooldown.isComplete) {
            stringResource(R.string.long_wait_ready)
        } else {
            pluralStringResource(R.plurals.long_wait_running, hours, hours)
        },
        onClick = if (cooldown.isComplete) ({ actions.onNavigate(Destination.COOLDOWN) }) else null,
    ) {
        PrimaryButton(stringResource(R.string.cooldown_stay), actions.onCancelChange, Modifier.fillMaxWidth())
    }
}

/** Nobody is trapped (invariant N1). The way out stands at the end, where nobody comes upon it by chance. */
@Composable
private fun TurnOff(onTurnOff: () -> Unit) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    SectionTitle(stringResource(R.string.protection_turn_off_title))
    Paragraph(stringResource(R.string.protection_turn_off_detail))
    HoldToTurnOff(
        text = stringResource(R.string.home_hold),
        action = HoldAction(
            stateText = stringResource(R.string.switch_on),
            actionLabel = stringResource(R.string.turn_off),
            onHeld = { stage.held = it },
            onDone = onTurnOff,
            onPulse = { place, held -> stage.drop(place.x / density, place.y / density, HOLD_WEIGHT + held) },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .testTag(TestTags.PROTECTION_TURN_OFF),
    )
}

private const val HEADER = 72

/** The page has a title of its own above the arches, so they stand on a little less room. */
private const val LOWER = 0.06f
private const val HOLD_WEIGHT = 0.6f
private const val MILLIS_PER_HOUR = 3_600_000L
