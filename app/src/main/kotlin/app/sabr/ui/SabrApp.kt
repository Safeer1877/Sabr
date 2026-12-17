package app.sabr.ui

import android.Manifest
import android.app.Activity
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.ui.design.StudioBackground
import app.sabr.ui.design.TouchGlowLayer
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AlwaysOnReminderDialog
import app.sabr.ui.screens.CalmScreen
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.DiagnosticsScreen
import app.sabr.ui.screens.HardenedScreen
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.OnboardingScreen
import app.sabr.ui.screens.SettingsScreen
import app.sabr.ui.screens.SetupScreen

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
        if (state.activationRequested) viewModel.onActivationHandled()
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        StudioBackground {
            TouchGlowLayer {
                ScreenTransitions(state, viewModel, consentDeclined, beginActivation, themeMode, onThemeMode)
            }
        }
    }
    if (state.showAlwaysOnReminder) {
        AlwaysOnReminderDialog(state.reminderMentionsLockdown, onDismiss = viewModel::dismissAlwaysOnReminder)
    }
}

/** Where the user is. Deeper screens slide in from the side; the calm moments rise gently into view. */
private enum class Screen(val depth: Int, val isCalm: Boolean = false) {
    ONBOARDING(0),
    HOME(1),
    COOLDOWN(2, isCalm = true),
    CALM(2, isCalm = true),
    SETTINGS(2),
    SETUP(2),
    HARDENED(SUBPAGE),
    DIAGNOSTICS(SUBPAGE),
    ALLOWLIST(SUBPAGE),
}

private const val SUBPAGE = 3

private fun SabrUiState.screen(): Screen = when {
    !isOnboarded -> Screen.ONBOARDING
    destination == Destination.COOLDOWN && cooldown != null -> Screen.COOLDOWN
    destination == Destination.CALM -> Screen.CALM
    destination == Destination.DIAGNOSTICS -> Screen.DIAGNOSTICS
    destination == Destination.ALLOWLIST -> Screen.ALLOWLIST
    destination == Destination.HARDENED -> Screen.HARDENED
    destination == Destination.SETTINGS -> Screen.SETTINGS
    destination == Destination.SETUP -> Screen.SETUP
    else -> Screen.HOME
}

private fun AnimatedContentTransitionScope<Screen>.screenTransition(): ContentTransform {
    val target = targetState
    val initial = initialState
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
    consentDeclined: Boolean,
    beginActivation: () -> Unit,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    // The countdown screen stays drawn while it fades out, after its countdown has already ended.
    val lastCooldown = remember { LastCooldown() }
    state.cooldown?.let { lastCooldown.value = it }
    AnimatedContent(
        targetState = state.screen(),
        transitionSpec = { screenTransition() },
        label = "screen",
    ) { screen ->
        CurrentScreen(
            screen,
            state,
            viewModel,
            consentDeclined,
            beginActivation,
            lastCooldown.value,
            themeMode,
            onThemeMode,
        )
    }
}

private class LastCooldown {
    var value: CooldownUi? = null
}

@Composable
private fun CurrentScreen(
    screen: Screen,
    state: SabrUiState,
    viewModel: MainViewModel,
    consentDeclined: Boolean,
    beginActivation: () -> Unit,
    cooldown: CooldownUi?,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    val context = LocalContext.current
    when (screen) {
        Screen.ONBOARDING -> OnboardingScreen(consentDeclined = consentDeclined, onTurnOn = beginActivation)
        Screen.COOLDOWN -> if (cooldown != null) {
            CooldownScreen(
                cooldown = cooldown,
                dayNumber = state.dayNumber,
                reflections = viewModel.reflections,
                onConfirm = viewModel::confirmCooldown,
                onStay = viewModel::cancelCooldown,
            )
        }
        Screen.CALM -> CalmScreen(
            reflections = viewModel.reflections,
            onDone = { viewModel.navigate(Destination.HOME) },
        )
        Screen.DIAGNOSTICS -> DiagnosticsScreen(
            events = viewModel.events,
            onBack = { viewModel.navigate(Destination.SETTINGS) },
        )
        Screen.ALLOWLIST -> AllowlistScreen(
            allowedHosts = state.settings.allowedHosts,
            onAllow = viewModel::requestAllowSite,
            onRemove = viewModel::removeAllowedSite,
            onBack = { viewModel.navigate(Destination.SETTINGS) },
        )
        Screen.HARDENED -> HardenedScreen(
            state = state,
            onToggle = { enabled -> viewModel.requestChange(state.settings.copy(hardenedMode = enabled)) },
            onBack = { viewModel.navigate(Destination.SETTINGS) },
        )
        Screen.SETTINGS -> SettingsScreen(
            state = state,
            themeMode = themeMode,
            onThemeMode = onThemeMode,
            onChange = viewModel::requestChange,
            onNavigate = viewModel::navigate,
        )
        Screen.SETUP -> SetupScreen(health = state.health, onDone = { viewModel.navigate(Destination.HOME) })
        Screen.HOME -> HomeScreen(
            state = state,
            onTurnOn = beginActivation,
            onRestart = {
                if (VpnService.prepare(context) == null) viewModel.restartProtection() else beginActivation()
            },
            onTurnOff = viewModel::requestTurnOff,
            onNavigate = viewModel::navigate,
        )
    }
}

private const val ENTER_MILLIS = 360
private const val EXIT_MILLIS = 180
private const val SLIDE_DIVISOR = 5
