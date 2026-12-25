package app.sabr.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.guard.GuardSettings
import app.sabr.core.journey.Trigger
import app.sabr.ui.CooldownUi
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.OnGround
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SlideToConfirm
import app.sabr.ui.design.comesForward
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.sculpted

class CooldownActions(
    /** The wait is over and the user goes through with it. The reason they gave comes with it, if they gave one. */
    val onConfirm: (Trigger?) -> Unit,
    /** The user decided to stay, and gave a reason or not. */
    val onStay: (Trigger?) -> Unit,
    /** The user goes back while a long wait runs on. */
    val onLeave: () -> Unit,
    /** The user put Sabr away, which ends a short wait. */
    val onPutAway: () -> Unit,
    val onHelp: (Trigger, HelpAction) -> Unit,
    val onDhikr: (String) -> Unit,
)

/**
 * The wait before focus is turned off. The time stands large in the window until the user scrolls to read;
 * then it leaves the words alone and goes on in a small clock at the top.
 */
@Composable
fun CooldownScreen(
    cooldown: CooldownUi,
    dayNumber: Int,
    guard: GuardSettings,
    reflections: ReflectionLibrary,
    actions: CooldownActions,
) {
    val activity = LocalContext.current.findActivity()
    var reason by rememberSaveable { mutableStateOf<Trigger?>(null) }
    val scroll = rememberScrollState()
    // The 24 hour wait runs in the background, so leaving this screen does not end it.
    if (!cooldown.isLongWait) KeepScreenOn()
    BackHandler(onBack = if (cooldown.isLongWait) actions.onLeave else ({ actions.onStay(reason) }))
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!cooldown.isLongWait && activity?.isChangingConfigurations != true) actions.onPutAway()
    }
    Box(Modifier.fillMaxSize()) {
        ScreenColumn(
            scroll = scroll,
            sideMargin = Spacing.lg,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Waiting(cooldown)
            ConfirmWhenComplete(cooldown.isComplete) { actions.onConfirm(reason) }
            PrimaryButton(
                text = stringResource(R.string.cooldown_stay),
                onClick = { actions.onStay(reason) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestTags.COOLDOWN_STAY),
            )
            Text(
                text = pluralStringResource(R.plurals.cooldown_streak, dayNumber, dayNumber),
                style = MaterialTheme.typography.labelLarge,
                color = LocalWindowColors.current.inkSoft,
                textAlign = TextAlign.Center,
            )
            WhatIsHappening(
                reason = reason,
                guard = guard,
                onReason = { reason = it },
                onHelp = { help -> reason?.let { actions.onHelp(it, help) } },
                modifier = Modifier
                    .padding(top = Spacing.lg)
                    .comesForward(),
            )
            VersePassage(
                reflections,
                Modifier
                    .padding(top = Spacing.xl)
                    .comesForward(),
            )
            TasbihCounter(
                reflections,
                actions.onDhikr,
                Modifier
                    .padding(top = Spacing.xl)
                    .comesForward(),
            )
        }
        SmallClock(cooldown, scroll, Modifier.align(Alignment.TopCenter))
    }
}

/** The time that is left, once the large one has gone. TalkBack already knows the large one. */
@Composable
private fun SmallClock(cooldown: CooldownUi, scroll: ScrollState, modifier: Modifier = Modifier) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    val isGone by remember(stage, density) { derivedStateOf { scroll.value / density > stage.height * CLOCK_FROM } }
    AnimatedVisibility(
        visible = isGone,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(top = Spacing.xs)
            .clearAndSetSemantics { },
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
    ) {
        OnGround {
            Text(
                text = countdownText(cooldown),
                style = MaterialTheme.typography.titleMedium,
                color = LocalWindowColors.current.ink,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(LocalWindowColors.current.ground)
                    .padding(horizontal = 18.dp, vertical = Spacing.sm),
            )
        }
    }
}

internal fun countdownText(cooldown: CooldownUi?): String {
    val seconds = cooldown?.secondsLeft ?: 0
    val rest = seconds % SECONDS_PER_MINUTE
    return "${sculpted(seconds / SECONDS_PER_MINUTE)}:${sculpted(rest / DECIMAL)}${sculpted(rest % DECIMAL)}"
}

/** The time that is left floats in the window, between a word of calm and the reason for the wait. */
@Composable
private fun Waiting(cooldown: CooldownUi) {
    val seconds = cooldown.secondsLeft
    val description = stringResource(
        R.string.cooldown_remaining_description,
        seconds / SECONDS_PER_MINUTE,
        seconds % SECONDS_PER_MINUTE,
    )
    Box(contentAlignment = Alignment.TopCenter) {
        StageSpace(
            Modifier
                .testTag(TestTags.COOLDOWN_TIMER)
                .semantics { contentDescription = description },
        )
        Text(
            text = stringResource(R.string.cooldown_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .padding(top = Spacing.lg)
                .semantics { heading() },
        )
    }
    Text(
        text = explanation(cooldown),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        color = LocalWindowColors.current.inkSoft,
    )
}

@Composable
private fun explanation(cooldown: CooldownUi): String {
    val change = stringResource(
        if (cooldown.turnsOff) R.string.cooldown_change_off else R.string.cooldown_change_weaken,
    )
    return if (cooldown.isLongWait) change else change + "\n" + stringResource(R.string.cooldown_subtitle)
}

// Bringing a node into view was experimental in older Compose releases; the opt-in is harmless now.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConfirmWhenComplete(isComplete: Boolean, onConfirm: () -> Unit) {
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(isComplete) {
        if (isComplete) bringIntoView.bringIntoView()
    }
    AnimatedVisibility(visible = isComplete, enter = fadeIn() + expandVertically()) {
        Column(
            modifier = Modifier
                .bringIntoViewRequester(bringIntoView)
                .padding(vertical = Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(R.string.cooldown_ready), style = MaterialTheme.typography.titleMedium)
            SlideToConfirm(
                label = stringResource(R.string.cooldown_confirm),
                onConfirm = onConfirm,
                modifier = Modifier.testTag(TestTags.COOLDOWN_CONFIRM),
            )
            Text(
                stringResource(R.string.cooldown_slide),
                style = MaterialTheme.typography.bodySmall,
                color = LocalWindowColors.current.inkSoft,
            )
        }
    }
}

/** The last second is shown until it is over. */
internal val CooldownUi.secondsLeft: Int
    get() = ((remainingMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60
private const val DECIMAL = 10
private const val CLOCK_FROM = 0.5f
