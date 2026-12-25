package app.sabr.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.core.protection.Milestones
import app.sabr.core.touch.Feelings
import app.sabr.system.SetupStep
import app.sabr.ui.CooldownUi
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.HoldAction
import app.sabr.ui.design.HoldToTurnOff
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.today
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageAbove
import kotlinx.coroutines.delay

class HomeActions(
    val onTurnOn: () -> Unit = {},
    val onTurnOff: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onCancelChange: () -> Unit = {},
    val onNavigate: (Destination) -> Unit = {},
    val onStep: (StepOfNow) -> Unit = {},
)

/**
 * Home holds only what matters in the moment: the days, floating in the window; the words of today; and,
 * quietly, the way to turn focus off.
 */
@Composable
fun HomeScreen(
    state: SabrUiState,
    actions: HomeActions,
    practice: Practice = Practice(),
    words: WordsOfToday? = null,
    step: StepOfNow = StepOfNow(),
    scroll: ScrollState = rememberScrollState(),
) {
    BoxWithConstraints(Modifier.fillMaxSize().aboveHorizon()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .edgeFade(top = PLACE_FADE_TOP.dp, bottom = Spacing.sm)
                .verticalScroll(scroll),
        ) {
            StageAbove(
                available = this@BoxWithConstraints.maxHeight,
                above = placeTop(),
                modifier = Modifier.spinOnTap(placeTop()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    DaysText(state) { actions.onNavigate(Destination.YEARS) }
                    HomeNotices(state, actions)
                }
                Column {
                    // What needs the user comes first, and the words wait behind the button.
                    MomentOfToday(practice, words.takeUnless { state.hasNotice() }) {
                        actions.onNavigate(Destination.MOMENT)
                    }
                    StepButton(
                        step,
                        practice.on(today()).hadMoment,
                        isMain = state.settings.isOn,
                    ) { actions.onStep(step) }
                    HomeButtons(state, actions)
                }
            }
        }
    }
}

/** A tap on the number spins it and sends a ring over the glass, only because it is lovely to touch. */
@Composable
private fun Modifier.spinOnTap(top: Dp): Modifier {
    val stage = LocalWindowStage.current
    val feedback = rememberFeeling(Feelings.drop(TAP_WEIGHT))
    return pointerInput(stage, top) {
        detectTapGestures { place ->
            feedback()
            stage.spins++
            stage.drop(place.x / density, place.y / density + top.value, TAP_WEIGHT)
        }
    }
}

@Composable
private fun DaysText(state: SabrUiState, onOpen: () -> Unit) {
    val feedback = rememberTapFeedback()
    val open = {
        feedback()
        onOpen()
    }
    val label = stringResource(R.string.years_open)
    val description = when {
        !state.isFilterReady -> stringResource(R.string.home_status_error)
        state.settings.isOn -> pluralStringResource(R.plurals.home_streak, state.dayNumber, state.dayNumber)
        else -> stringResource(R.string.home_status_off)
    }
    val title = when {
        !state.isFilterReady || !state.settings.isOn -> description
        else -> pluralStringResource(R.plurals.home_streak_label, state.dayNumber)
    }
    val detail = if (state.settings.isOn) {
        starsText(
            state.stars,
            state.dayNumber,
        )
    } else {
        stringResource(R.string.home_off_detail)
    }
    UnderStage(
        title,
        detail,
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = open)
            .clearAndSetSemantics {
                testTag = TestTags.HOME_STATUS
                contentDescription = "$description. $detail"
                role = Role.Button
                onClick(label) {
                    open()
                    true
                }
            },
    )
}

@Composable
private fun starsText(stars: Int, day: Int): String {
    val milestone = Milestones.nextFrom(day)
    if (milestone == day) return stringResource(R.string.home_milestone_reached, day)
    val left = milestone - day
    return pluralStringResource(R.plurals.home_stars, stars, stars) + " " +
        pluralStringResource(R.plurals.home_milestone_left, left, left, milestone)
}

@Composable
private fun HomeButtons(state: SabrUiState, actions: HomeActions) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    val wide = Modifier.fillMaxWidth()
    Column(
        modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (state.settings.isOn) {
            HoldToTurnOff(
                text = stringResource(R.string.home_hold),
                action = HoldAction(
                    stateText = stringResource(R.string.switch_on),
                    actionLabel = stringResource(R.string.turn_off),
                    onHeld = { stage.held = it },
                    onDone = actions.onTurnOff,
                    onPulse = { place, held -> stage.drop(place.x / density, place.y / density, HOLD_WEIGHT + held) },
                ),
                modifier = wide.testTag(TestTags.HOME_TURN_OFF),
            )
        } else {
            PrimaryButton(stringResource(R.string.home_turn_on), actions.onTurnOn, wide)
        }
    }
}

/** What Home has to say besides the days, apart from a short stall that mostly ends by itself. */
private fun SabrUiState.hasNotice(): Boolean = isTampered || !isFilterReady || health.problems.isNotEmpty() ||
    cooldown?.isLongWait == true || settings.isOn && (health.pendingSteps.isNotEmpty() || !isProtectionRunning)

/** Anything that needs the user shows here in one short line, never as a wall of settings. */
@Composable
private fun HomeNotices(state: SabrUiState, actions: HomeActions) {
    val isStalled = state.settings.isOn && !state.isProtectionRunning
    var showStall by remember { mutableStateOf(false) }
    LaunchedEffect(isStalled) {
        showStall = false
        if (isStalled) {
            delay(STALL_GRACE_MILLIS)
            showStall = true
        }
    }
    // What the guard was asked to do is worth words of its own: the user believes that it already works.
    val isGuardWaiting = SetupStep.GUARD in state.health.pendingSteps
    val steps = state.health.pendingSteps.size
    Column {
        AnimatedVisibility(
            visible = showStall,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Notice(stringResource(R.string.home_not_running)) {
                PrimaryButton(stringResource(R.string.home_restart), actions.onRestart, Modifier.fillMaxWidth())
            }
        }
        state.cooldown?.takeIf { it.isLongWait }?.let { WaitingChange(it, actions) }
        if (!state.isFilterReady) Notice(stringResource(R.string.home_status_error_detail))
        if (state.isTampered) Notice(stringResource(R.string.home_status_tampered))
        if (state.settings.isOn && isGuardWaiting) {
            Notice(
                stringResource(R.string.home_guard_waiting),
                onClick = { actions.onNavigate(Destination.GUARD_SETUP) },
            )
        } else if (state.settings.isOn && steps > 0) {
            Notice(
                pluralStringResource(R.plurals.setup_steps_left, steps, steps),
                onClick = { actions.onNavigate(Destination.SETUP) },
            )
        }
        if (state.health.problems.isNotEmpty()) {
            Notice(stringResource(R.string.section_problems), onClick = { actions.onNavigate(Destination.SETTINGS) })
        }
    }
}

/** A weakening change that is waiting out its 24 hours, always one tap from being cancelled. */
@Composable
private fun WaitingChange(cooldown: CooldownUi, actions: HomeActions) {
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

private const val TAP_WEIGHT = 0.55f
private const val HOLD_WEIGHT = 0.6f
private const val STALL_GRACE_MILLIS = 3_000L
private const val MILLIS_PER_HOUR = 3_600_000L
