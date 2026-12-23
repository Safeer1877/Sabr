package app.sabr.ui

import android.Manifest
import android.app.Activity
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.ui.design.StudioBackground
import app.sabr.ui.design.TouchGlowLayer
import app.sabr.ui.screens.AlwaysOnReminderDialog
import app.sabr.ui.screens.BottomTabs
import app.sabr.ui.screens.Tab

@Composable
fun SabrApp(viewModel: MainViewModel, themeMode: ThemeMode, onThemeMode: (ThemeMode) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var consentDeclined by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onResumed()
    }
    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        consentDeclined = result.resultCode != Activity.RESULT_OK
        if (!consentDeclined) {
            if (!state.isOnboarded) viewModel.navigate(Destination.SETUP)
            viewModel.onVpnConsentGranted()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val beginActivation = {
        val consentIntent = VpnService.prepare(context)
        if (consentIntent != null) {
            vpnConsent.launch(consentIntent)
        } else {
            if (!state.isOnboarded) viewModel.navigate(Destination.SETUP)
            viewModel.onVpnConsentGranted()
        }
    }
    LaunchedEffect(state.activationRequested, state.isOnboarded) {
        if (state.activationRequested && state.isOnboarded) beginActivation()
        if (state.activationRequested) viewModel.setActivationRequested(false)
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        StudioBackground {
            TouchGlowLayer {
                val appearance = Appearance(themeMode, onThemeMode)
                ScreenTransitions(state, viewModel, Activation(consentDeclined, beginActivation), appearance)
                val tab = state.screen().tab
                AnimatedVisibility(
                    visible = tab != null,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    BottomTabs(selected = tab ?: Tab.HOME, onNavigate = viewModel::navigate)
                }
            }
        }
    }
    if (state.showAlwaysOnReminder) {
        AlwaysOnReminderDialog(state.reminderMentionsLockdown, onDismiss = viewModel::dismissAlwaysOnReminder)
    }
}

private fun AnimatedContentTransitionScope<Screen>.screenTransition(): ContentTransform {
    val target = targetState
    val initial = initialState
    if (target.tab != null && initial.tab != null) {
        return fadeIn(tween(ENTER_MILLIS)) togetherWith fadeOut(tween(EXIT_MILLIS))
    }
    if (target.isCalm || initial.isCalm) {
        return (fadeIn(tween(ENTER_MILLIS, delayMillis = EXIT_MILLIS / 2)) + scaleIn(tween(ENTER_MILLIS), initialScale = 0.94f))
            .togetherWith(fadeOut(tween(EXIT_MILLIS)) + scaleOut(tween(EXIT_MILLIS), targetScale = 1.04f))
    }
    val direction = if (target.depth >= initial.depth) 1 else -1
    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    return (
        fadeIn(tween(ENTER_MILLIS, delayMillis = EXIT_MILLIS / 2)) +
            slideInHorizontally(slide) { width -> direction * width / SLIDE_DIVISOR }
        ).togetherWith(
        fadeOut(tween(EXIT_MILLIS)) + slideOutHorizontally(slide) { width -> -direction * width / SLIDE_DIVISOR },
    )
}

@Composable
private fun ScreenTransitions(
    state: SabrUiState,
    viewModel: MainViewModel,
    activation: Activation,
    appearance: Appearance,
) {
    // The countdown screen stays drawn while it fades out, after its countdown has already ended.
    val lastCooldown = remember { LastCooldown() }
    state.cooldown?.let { lastCooldown.value = it }
    AnimatedContent(
        targetState = state.screen(),
        transitionSpec = { screenTransition() },
        label = "screen",
    ) { screen ->
        CurrentScreen(screen, state.copy(cooldown = lastCooldown.value), viewModel, activation, appearance)
    }
}

private class LastCooldown {
    var value: CooldownUi? = null
}

private const val ENTER_MILLIS = 360
private const val EXIT_MILLIS = 180
private const val SLIDE_DIVISOR = 5
