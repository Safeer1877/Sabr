package app.sabr.ui

import android.Manifest
import android.app.Activity
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AlwaysOnReminderDialog
import app.sabr.ui.screens.CalmScreen
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.DiagnosticsScreen
import app.sabr.ui.screens.HardenedScreen
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.OnboardingScreen

@Composable
fun SabrApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var consentDeclined by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onResumed()
    }
    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        consentDeclined = result.resultCode != Activity.RESULT_OK
        if (!consentDeclined) {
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
            viewModel.onVpnConsentGranted()
        }
    }
    LaunchedEffect(state.activationRequested, state.isOnboarded) {
        if (state.activationRequested && state.isOnboarded) beginActivation()
        if (state.activationRequested) viewModel.onActivationHandled()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CurrentScreen(state, viewModel, consentDeclined, beginActivation)
        if (state.showAlwaysOnReminder) {
            AlwaysOnReminderDialog(state.reminderMentionsLockdown, onDismiss = viewModel::dismissAlwaysOnReminder)
        }
    }
}

@Composable
private fun CurrentScreen(
    state: SabrUiState,
    viewModel: MainViewModel,
    consentDeclined: Boolean,
    beginActivation: () -> Unit,
) {
    val context = LocalContext.current
    val cooldown = state.cooldown
    when {
        !state.isOnboarded -> OnboardingScreen(consentDeclined = consentDeclined, onTurnOn = beginActivation)
        state.destination == Destination.COOLDOWN && cooldown != null -> CooldownScreen(
            cooldown = cooldown,
            dayNumber = state.dayNumber,
            reflections = viewModel.reflections,
            onConfirm = viewModel::confirmCooldown,
            onStay = viewModel::cancelCooldown,
        )
        state.destination == Destination.CALM -> CalmScreen(
            reflections = viewModel.reflections,
            onDone = { viewModel.navigate(Destination.HOME) },
        )
        state.destination == Destination.DIAGNOSTICS -> DiagnosticsScreen(
            events = viewModel.events,
            onBack = { viewModel.navigate(Destination.HOME) },
        )
        state.destination == Destination.ALLOWLIST -> AllowlistScreen(
            allowedHosts = state.settings.allowedHosts,
            onAllow = viewModel::requestAllowSite,
            onRemove = viewModel::removeAllowedSite,
            onBack = { viewModel.navigate(Destination.HOME) },
        )
        state.destination == Destination.HARDENED -> HardenedScreen(
            state = state,
            onToggle = { enabled -> viewModel.requestChange(state.settings.copy(hardenedMode = enabled)) },
            onBack = { viewModel.navigate(Destination.HOME) },
        )
        else -> HomeScreen(
            state = state,
            onTurnOn = beginActivation,
            onRestart = {
                if (VpnService.prepare(context) == null) viewModel.restartProtection() else beginActivation()
            },
            onChange = viewModel::requestChange,
            onTurnOff = viewModel::requestTurnOff,
            onNavigate = viewModel::navigate,
        )
    }
}
