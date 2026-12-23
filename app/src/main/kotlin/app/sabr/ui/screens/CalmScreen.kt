package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.Spacing
import app.sabr.ui.design.GlassButton
import app.sabr.ui.design.GlassSurface
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.rememberMotionEnabled
import kotlinx.coroutines.delay

@Composable
fun CalmScreen(reflections: ReflectionLibrary, intention: String, onOvercame: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onDone)
    ScreenColumn(
        modifier = Modifier.padding(horizontal = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Text(
            text = stringResource(R.string.calm_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = Spacing.xl)
                .semantics { heading() },
        )
        Text(
            text = stringResource(R.string.calm_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BreathingOrb()
        if (intention.isNotEmpty()) IntentionCard(intention)
        VerseCard(reflections)
        TasbihCounter(reflections)
        PrimaryButton(stringResource(R.string.calm_passed), onClick = onOvercame, modifier = Modifier.fillMaxWidth())
        GlassButton(
            text = stringResource(R.string.calm_message_friend),
            onClick = { context.shareText(context.getString(R.string.calm_message_text)) },
            modifier = Modifier.fillMaxWidth(),
        )
        QuietButton(stringResource(R.string.back), onClick = onDone)
    }
}

/** Breathe with the circle: in as it grows, out, for longer, as it sinks. */
@Composable
private fun BreathingOrb() {
    val hasMotion = rememberMotionEnabled()
    val scale = remember { Animatable(if (hasMotion) SMALL else 1f) }
    var isBreathingIn by remember { mutableStateOf(true) }
    // The words keep their own time, so they still guide the breath on a phone with animations off.
    LaunchedEffect(Unit) {
        while (true) {
            delay(if (isBreathingIn) IN_MILLIS else OUT_MILLIS)
            isBreathingIn = !isBreathingIn
        }
    }
    if (hasMotion) {
        LaunchedEffect(isBreathingIn) {
            scale.animateTo(
                if (isBreathingIn) 1f else SMALL,
                tween((if (isBreathingIn) IN_MILLIS else OUT_MILLIS).toInt()),
            )
        }
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ORB.dp)) {
        GlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
            shape = CircleShape,
            strong = true,
            content = {},
        )
        Text(
            stringResource(if (isBreathingIn) R.string.calm_breathe_in else R.string.calm_breathe_out),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun IntentionCard(intention: String) {
    GlassSurface(modifier = Modifier.fillMaxWidth(), strong = true) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                stringResource(R.string.calm_your_words),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(intention, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private const val ORB = 180
private const val SMALL = 0.6f
private const val IN_MILLIS = 4_000L
private const val OUT_MILLIS = 6_000L
