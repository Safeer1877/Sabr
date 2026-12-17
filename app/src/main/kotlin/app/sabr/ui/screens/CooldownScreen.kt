package app.sabr.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

@Composable
fun CooldownScreen(
    cooldown: CooldownUi,
    dayNumber: Int,
    reflections: ReflectionLibrary,
    onConfirm: () -> Unit,
    onStay: () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    KeepScreenOn()
    BackHandler(onBack = onStay)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) onStay()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Text(
            text = stringResource(R.string.cooldown_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(if (cooldown.turnsOff) R.string.cooldown_change_off else R.string.cooldown_change_weaken) +
                ". " + stringResource(R.string.cooldown_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CountdownRing(cooldown)
        Text(
            text = pluralStringResource(R.plurals.cooldown_streak, dayNumber, dayNumber),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onStay,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TestTags.COOLDOWN_STAY),
        ) {
            Text(stringResource(R.string.cooldown_stay))
        }
        VerseCard(reflections)
        TasbihCounter(reflections)
        if (cooldown.isComplete) {
            Text(stringResource(R.string.cooldown_ready), style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(
                onClick = onConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TestTags.COOLDOWN_CONFIRM),
            ) {
                Text(stringResource(R.string.cooldown_confirm), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun CountdownRing(cooldown: CooldownUi) {
    val totalSeconds = (cooldown.remainingMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    val minutes = (totalSeconds / SECONDS_PER_MINUTE).toInt()
    val seconds = (totalSeconds % SECONDS_PER_MINUTE).toInt()
    val description = stringResource(R.string.cooldown_remaining_description, minutes, seconds)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(RING_SIZE.dp)
            .testTag(TestTags.COOLDOWN_TIMER)
            .semantics { contentDescription = description },
    ) {
        CircularProgressIndicator(
            progress = { cooldown.completedFraction },
            modifier = Modifier.fillMaxSize(),
            strokeWidth = RING_STROKE.dp,
            trackColor = MaterialTheme.colorScheme.surfaceContainer,
        )
        Text(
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
private const val RING_STROKE = 10
private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
