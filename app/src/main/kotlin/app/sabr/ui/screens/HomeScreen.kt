package app.sabr.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sabr.R
import app.sabr.ui.CooldownUi
import app.sabr.ui.Destination
import app.sabr.ui.LocalGlass
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.GlassSurface
import app.sabr.ui.design.Led
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.ProtectionSwitch
import app.sabr.ui.design.SculptedText
import kotlinx.coroutines.delay

/**
 * Home holds only what matters in the moment: the streak, sculpted large; the switch that keeps
 * protection on; and a way to ask for help. Everything else lives behind the gear.
 */
@Composable
fun HomeScreen(
    state: SabrUiState,
    onTurnOn: () -> Unit,
    onRestart: () -> Unit,
    onTurnOff: () -> Unit,
    onNavigate: (Destination) -> Unit,
    onCancelChange: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(bottom = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            TopBar(state, onOpenSettings = { onNavigate(Destination.SETTINGS) })
            StreakHero(state)
            state.cooldown?.takeIf { it.isLongWait }?.let { WaitingChange(it, onNavigate, onCancelChange) }
            SwitchSection(state, onTurnOn, onTurnOff, onRestart, onNavigate)
            StrugglingCard(onClick = { onNavigate(Destination.CALM) })
            TabBarSpace()
        }
    }
}

@Composable
private fun TopBar(state: SabrUiState, onOpenSettings: () -> Unit) {
    val glass = LocalGlass.current
    val status = when {
        !state.isFilterReady -> stringResource(R.string.home_status_error)
        state.settings.isOn -> stringResource(R.string.home_status_on)
        else -> stringResource(R.string.home_status_off)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.md, top = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Led(
            color = if (state.isFilterReady) glass.accent else glass.warning,
            lit = state.settings.isOn || !state.isFilterReady,
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        val settingsLabel = stringResource(R.string.settings_title)
        GlassSurface(
            modifier = Modifier
                .size(48.dp)
                .testTag(TestTags.SETTINGS_OPEN),
            shape = CircleShape,
            strong = true,
            onClick = onOpenSettings,
            onClickLabel = settingsLabel,
        ) {
            Icon(
                Icons.Filled.Settings,
                contentDescription = settingsLabel,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun StreakHero(state: SabrUiState) {
    val isShort = isShortScreen()
    val description = when {
        !state.isFilterReady -> stringResource(R.string.home_status_error)
        state.settings.isOn -> pluralStringResource(R.plurals.home_streak, state.dayNumber, state.dayNumber)
        else -> stringResource(R.string.home_status_off)
    }
    Column(
        modifier = Modifier
            .padding(vertical = if (isShort) Spacing.xs else Spacing.lg)
            .clearAndSetSemantics {
                testTag = TestTags.HOME_STATUS
                contentDescription = description
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            !state.isFilterReady -> Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = LocalGlass.current.warning,
                modifier = Modifier.size(96.dp),
            )
            state.settings.isOn -> AnimatedContent(
                targetState = state.dayNumber,
                transitionSpec = {
                    (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut())
                },
                label = "streak",
            ) { day ->
                val hero = MaterialTheme.typography.displayLarge
                val size = if (isShort) 96.sp else if (day >= THREE_DIGITS) 116.sp else 156.sp
                SculptedText(text = day.toString(), style = hero.copy(fontSize = size, lineHeight = size))
            }
            else -> SculptedText(
                text = stringResource(R.string.tile_off_subtitle),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp, lineHeight = 104.sp),
            )
        }
        if (state.settings.isOn && state.isFilterReady) {
            Text(
                text = pluralStringResource(R.plurals.home_streak_label, state.dayNumber),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchSection(
    state: SabrUiState,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onRestart: () -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val isOn = state.settings.isOn
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        StatusAlerts(state, onRestart, onNavigate)
        ProtectionSwitch(
            isOn = isOn,
            onTurnOn = onTurnOn,
            onTurnOff = onTurnOff,
            stateText = stringResource(if (isOn) R.string.switch_on else R.string.tile_off_subtitle),
            actionLabel = stringResource(if (isOn) R.string.turn_off else R.string.home_turn_on),
            modifier = Modifier
                .padding(top = Spacing.sm)
                .then(if (isOn) Modifier.testTag(TestTags.HOME_TURN_OFF) else Modifier),
        )
        Text(
            text = stringResource(if (isOn) R.string.home_hold_to_turn_off else R.string.home_tap_to_turn_on),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Anything wrong shows here as one small amber-lit card, never as a wall of settings. */
@Composable
private fun StatusAlerts(state: SabrUiState, onRestart: () -> Unit, onNavigate: (Destination) -> Unit) {
    val isStalled = state.settings.isOn && !state.isProtectionRunning
    var showStall by remember { mutableStateOf(false) }
    LaunchedEffect(isStalled) {
        showStall = false
        if (isStalled) {
            delay(STALL_GRACE_MILLIS)
            showStall = true
        }
    }
    val steps = state.health.pendingSteps.size
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        AnimatedVisibility(
            visible = showStall,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            AlertCard(stringResource(R.string.home_not_running)) {
                PrimaryButton(
                    stringResource(R.string.home_restart),
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (!state.isFilterReady) AlertCard(stringResource(R.string.home_status_error_detail))
        if (state.isTampered) AlertCard(stringResource(R.string.home_status_tampered))
        if (state.settings.isOn && steps > 0) {
            AlertCard(
                pluralStringResource(R.plurals.setup_steps_left, steps, steps),
                onClick = { onNavigate(Destination.SETUP) },
            )
        }
        if (state.health.problems.isNotEmpty()) {
            AlertCard(stringResource(R.string.section_problems), onClick = { onNavigate(Destination.SETTINGS) })
        }
    }
}

/** A weakening change that is waiting out its 24 hours, always one tap from being cancelled. */
@Composable
private fun WaitingChange(cooldown: CooldownUi, onNavigate: (Destination) -> Unit, onCancel: () -> Unit) {
    val hours = (cooldown.remainingMillis / MILLIS_PER_HOUR).toInt() + 1
    AlertCard(
        text = if (cooldown.isComplete) {
            stringResource(R.string.long_wait_ready)
        } else {
            pluralStringResource(R.plurals.long_wait_running, hours, hours)
        },
        onClick = if (cooldown.isComplete) ({ onNavigate(Destination.COOLDOWN) }) else null,
        modifier = Modifier.padding(bottom = Spacing.md),
    ) {
        PrimaryButton(stringResource(R.string.cooldown_stay), onClick = onCancel, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun StrugglingCard(onClick: () -> Unit) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            IconTile(Icons.Filled.Favorite)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.home_struggling), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.home_struggling_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Chevron()
        }
    }
}

private const val STALL_GRACE_MILLIS = 3_000L
private const val MILLIS_PER_HOUR = 3_600_000L
private const val THREE_DIGITS = 100
