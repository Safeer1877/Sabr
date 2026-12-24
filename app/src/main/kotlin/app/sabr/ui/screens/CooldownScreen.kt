package app.sabr.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.CooldownUi
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.CountdownDial
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SculptedText
import app.sabr.ui.design.SlideToConfirm
import app.sabr.ui.design.focusDepth
import app.sabr.ui.design.rememberMotionEnabled

@Composable
fun CooldownScreen(
    cooldown: CooldownUi,
    dayNumber: Int,
    reflections: ReflectionLibrary,
    onConfirm: () -> Unit,
    onStay: () -> Unit,
    onLeave: () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    // The 24 hour wait runs in the background, so leaving this screen does not end it.
    if (!cooldown.isLongWait) KeepScreenOn()
    BackHandler(onBack = if (cooldown.isLongWait) onLeave else onStay)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!cooldown.isLongWait && activity?.isChangingConfigurations != true) onStay()
    }
    // Rack focus: while waiting, the verse and dhikr are sharp and the clock sits softly behind.
    // When the wait ends, they recede and the slide switch comes into focus.
    val motion = rememberMotionEnabled()
    val settled by animateFloatAsState(
        targetValue = if (cooldown.isComplete) 1f else 0f,
        animationSpec = tween(if (motion) RACK_MILLIS else 0),
        label = "rackFocus",
    )
    ScreenColumn(
        sideMargin = Spacing.md,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Column(
            modifier = Modifier.focusDepth(settled * RECEDED),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text(
                text = stringResource(R.string.cooldown_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(top = Spacing.lg)
                    .semantics { heading() },
            )
            Text(
                text = explanation(cooldown),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // On a small phone the clock comes first, so that the wait is seen without scrolling.
            val isShort = isShortScreen()
            val ring = Modifier.focusDepth(CLOCK_DEPTH * (1f - settled))
            if (isShort) CountdownRing(cooldown, ring)
            VerseCard(reflections)
            TasbihCounter(reflections)
            if (!isShort) CountdownRing(cooldown, ring)
            Text(
                text = pluralStringResource(R.plurals.cooldown_streak, dayNumber, dayNumber),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            PrimaryButton(
                text = stringResource(R.string.cooldown_stay),
                onClick = onStay,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestTags.COOLDOWN_STAY),
            )
        }
        ConfirmWhenComplete(cooldown.isComplete, settled, onConfirm)
    }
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
private fun ConfirmWhenComplete(isComplete: Boolean, focus: Float, onConfirm: () -> Unit) {
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(isComplete) {
        if (isComplete) bringIntoView.bringIntoView()
    }
    AnimatedVisibility(visible = isComplete, enter = fadeIn() + expandVertically()) {
        Column(
            modifier = Modifier
                .bringIntoViewRequester(bringIntoView)
                .focusDepth(1f - focus)
                .padding(bottom = Spacing.lg),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CountdownRing(cooldown: CooldownUi, modifier: Modifier = Modifier) {
    val totalSeconds = (cooldown.remainingMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    val minutes = (totalSeconds / SECONDS_PER_MINUTE).toInt()
    val seconds = (totalSeconds % SECONDS_PER_MINUTE).toInt()
    val description = stringResource(R.string.cooldown_remaining_description, minutes, seconds)
    CountdownDial(
        fraction = cooldown.completedFraction,
        modifier = modifier
            .size(RING_SIZE.dp)
            .testTag(TestTags.COOLDOWN_TIMER)
            .semantics { contentDescription = description },
    ) {
        SculptedText(
            text = stringResource(R.string.cooldown_remaining, minutes, seconds),
            style = MaterialTheme.typography.displayMedium,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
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

private const val RING_SIZE = 220
private const val RACK_MILLIS = 900
private const val RECEDED = 0.7f
private const val CLOCK_DEPTH = 0.45f
private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
