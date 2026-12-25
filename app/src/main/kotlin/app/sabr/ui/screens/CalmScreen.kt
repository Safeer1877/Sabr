package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.touch.Feelings
import app.sabr.core.window.Breathing
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.SoftButton
import app.sabr.ui.design.comesForward
import app.sabr.ui.window.LocalWindowStage
import kotlinx.coroutines.delay

/**
 * The light in the window grows and sinks, and the words say when to breathe. That, and the way out, is
 * all that is seen at first. Whoever wants to stay longer finds words and remembrance further down.
 */
@Composable
fun CalmScreen(
    reflections: ReflectionLibrary,
    intention: String,
    onDhikr: (String) -> Unit,
    onOvercame: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler(onBack = onDone)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val opening = maxHeight * OPENING
        ScreenColumn(
            sideMargin = Spacing.lg,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            BreathingSpace(opening, onOvercame)
            if (intention.isNotEmpty()) OwnWords(intention)
            VersePassage(reflections, Modifier.comesForward())
            TasbihCounter(reflections, onDhikr, Modifier.comesForward())
            SoftButton(
                text = stringResource(R.string.calm_message_friend),
                onClick = { context.shareText(context.getString(R.string.calm_message_text)) },
                modifier = Modifier.fillMaxWidth(),
            )
            QuietButton(stringResource(R.string.back), onClick = onDone)
        }
    }
}

@Composable
private fun BreathingSpace(height: Dp, onOvercame: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = height),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.calm_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = Spacing.xl)
                .semantics { heading() },
        )
        BreathWord()
        PrimaryButton(
            stringResource(R.string.calm_passed),
            onClick = onOvercame,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xl),
        )
    }
}

/** Follows the same breath as the light. The words also guide it on a phone with animations off. */
@Composable
private fun BreathWord() {
    val stage = LocalWindowStage.current
    var step by remember { mutableStateOf(Breathing.Step.IN) }
    LaunchedEffect(stage) {
        while (true) {
            step = Breathing.step(System.nanoTime() - stage.breathSince)
            delay(LOOK_MILLIS)
        }
    }
    // The breath can be felt too, so the eyes may close. It stops with the page.
    val touch = LocalTouch.current
    LaunchedEffect(step) {
        when (step) {
            Breathing.Step.IN -> touch.play(Feelings.breathIn)
            Breathing.Step.HOLD -> Unit
            Breathing.Step.OUT -> touch.play(Feelings.breathOut)
        }
    }
    DisposableEffect(touch) { onDispose { touch.stop() } }
    val colors = LocalWindowColors.current
    // The light behind the word is almost white at its fullest, so white words carry their own dusk.
    val dusk = with(LocalDensity.current) {
        if (colors.isDark) Shadow(colors.ground, blurRadius = DUSK.dp.toPx()) else null
    }
    // One word goes before the next one comes.
    AnimatedContent(
        step,
        transitionSpec = { fadeIn(tween(FADE_MILLIS, FADE_MILLIS)) togetherWith fadeOut(tween(FADE_MILLIS)) },
        label = "breath",
    ) { shown ->
        Text(
            text = stringResource(
                when (shown) {
                    Breathing.Step.IN -> R.string.calm_breathe_in
                    Breathing.Step.HOLD -> R.string.calm_hold
                    Breathing.Step.OUT -> R.string.calm_breathe_out
                },
            ),
            style = MaterialTheme.typography.headlineLarge.copy(shadow = dusk),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OwnWords(intention: String) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            stringResource(R.string.calm_your_words),
            style = MaterialTheme.typography.labelLarge,
            color = LocalWindowColors.current.inkSoft,
        )
        Text(intention, style = MaterialTheme.typography.titleLarge)
    }
}

/** A little of what comes next is in view, so it is plain that the page goes on. */
private const val OPENING = 0.86f
private const val LOOK_MILLIS = 100L
private const val FADE_MILLIS = 350
private const val DUSK = 14
