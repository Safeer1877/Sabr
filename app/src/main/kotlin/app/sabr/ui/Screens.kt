package app.sabr.ui

import android.net.VpnService
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sabr.core.journey.MomentKind
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.ui.screens.AdhkarScreen
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AllyGateScreen
import app.sabr.ui.screens.AllyScreen
import app.sabr.ui.screens.CalmScreen
import app.sabr.ui.screens.CityScreen
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.CreditsScreen
import app.sabr.ui.screens.DiagnosticsScreen
import app.sabr.ui.screens.GuardScreen
import app.sabr.ui.screens.GuardSetupScreen
import app.sabr.ui.screens.HardenedScreen
import app.sabr.ui.screens.HeartScreen
import app.sabr.ui.screens.HomeActions
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.JourneyScreen
import app.sabr.ui.screens.OnboardingScreen
import app.sabr.ui.screens.PausedAppsScreen
import app.sabr.ui.screens.PictureAppsScreen
import app.sabr.ui.screens.PrayerScreen
import app.sabr.ui.screens.PrayerSettingsScreen
import app.sabr.ui.screens.QiblaScreen
import app.sabr.ui.screens.SettingsScreen
import app.sabr.ui.screens.SetupScreen
import app.sabr.ui.screens.Tab
import app.sabr.ui.screens.TawbahScreen

internal class Activation(val wasDeclined: Boolean, val begin: () -> Unit)

/** Where the user is. Deeper screens slide in from the side; the calm moments rise gently into view. */
internal enum class Screen(val depth: Int, val isCalm: Boolean = false, val tab: Tab? = null) {
    ONBOARDING(0),
    HOME(TAB, tab = Tab.HOME),
    GUARD(TAB, tab = Tab.GUARD),
    PRAYER(TAB, tab = Tab.PRAYER),
    HEART(TAB, tab = Tab.HEART),
    COOLDOWN(PAGE, isCalm = true),
    CALM(PAGE, isCalm = true),
    SETTINGS(PAGE),
    SETUP(PAGE),
    GUARD_SETUP(PAGE),
    PAUSED_APPS(PAGE),
    PICTURE_APPS(PAGE),
    ALLY(PAGE),
    ALLY_GATE(SUBPAGE),
    PRAYER_SETTINGS(PAGE),
    QIBLA(PAGE),
    CITY(SUBPAGE),
    TAWBAH(PAGE),
    ADHKAR(PAGE),
    JOURNEY(PAGE),
    HARDENED(SUBPAGE),
    DIAGNOSTICS(SUBPAGE),
    CREDITS(SUBPAGE),
    ALLOWLIST(SUBPAGE),
}

private const val TAB = 1
private const val PAGE = 2
private const val SUBPAGE = 3

internal fun SabrUiState.screen(): Screen = when {
    !isOnboarded -> Screen.ONBOARDING
    destination == Destination.COOLDOWN && cooldown == null -> Screen.HOME
    !hasCity && (destination == Destination.QIBLA || destination == Destination.PRAYER_SETTINGS) -> Screen.PRAYER
    else -> Screen.valueOf(destination.name)
}

/** One of the four places, with its own [scroll]. */
@Composable
internal fun Place(
    tab: Tab,
    state: SabrUiState,
    viewModel: MainViewModel,
    activation: Activation,
    day: PrayerDay,
    scroll: ScrollState,
    companion: CompanionViewModel = viewModel(),
) {
    val context = LocalContext.current
    val go = viewModel::navigate
    when (tab) {
        Tab.HOME -> HomeScreen(
            state = state,
            actions = HomeActions(
                onTurnOn = activation.begin,
                onTurnOff = viewModel::requestTurnOff,
                onRestart = {
                    if (VpnService.prepare(context) == null) viewModel.restartProtection() else activation.begin()
                },
                onCancelChange = viewModel::cancelCooldown,
                onNavigate = go,
            ),
            scroll = scroll,
        )
        Tab.GUARD -> GuardScreen(state, onChange = viewModel::changeGuard, onNavigate = go, scroll = scroll)
        Tab.PRAYER -> {
            val settings by companion.prayers.settings.collectAsStateWithLifecycle()
            PrayerScreen(settings, day, onRemind = companion::remind, onNavigate = go, scroll = scroll)
        }
        Tab.HEART -> {
            val journey by companion.journey.collectAsStateWithLifecycle()
            HeartScreen(journey, companion.reflections, onNavigate = go, scroll = scroll)
        }
    }
}

/** Every screen that is not one of the four places. */
@Composable
internal fun CurrentScreen(
    screen: Screen,
    state: SabrUiState,
    viewModel: MainViewModel,
    activation: Activation,
    onLook: () -> Unit,
) {
    val go = viewModel::navigate
    when (screen) {
        Screen.ONBOARDING -> OnboardingScreen(consentDeclined = activation.wasDeclined, onTurnOn = activation.begin)
        Screen.COOLDOWN -> state.cooldown?.let { cooldown ->
            CooldownScreen(
                cooldown = cooldown,
                dayNumber = state.dayNumber,
                reflections = viewModel.reflections,
                onConfirm = viewModel::confirmCooldown,
                onStay = viewModel::cancelCooldown,
                onLeave = { go(Destination.HOME) },
            )
        }
        Screen.SETTINGS -> SettingsScreen(state, viewModel::requestChange, go, onLook)
        Screen.SETUP -> SetupScreen(health = state.health, onDone = { go(Destination.HOME) })
        Screen.DIAGNOSTICS -> DiagnosticsScreen(events = viewModel.events, onBack = { go(Destination.SETTINGS) })
        Screen.CREDITS -> CreditsScreen(viewModel.reflections.credits, onBack = { go(Destination.SETTINGS) })
        Screen.ALLOWLIST -> AllowlistScreen(
            allowedHosts = state.settings.allowedHosts,
            suggestedSite = state.siteToUnlock,
            onAllow = viewModel::requestAllowSite,
            onRemove = {
                viewModel.requestChange(
                    state.settings.copy(allowedHosts = state.settings.allowedHosts - it),
                )
            },
            onBack = { go(Destination.SETTINGS) },
        )
        Screen.HARDENED -> HardenedScreen(
            state = state,
            onToggle = { enabled -> viewModel.requestChange(state.settings.copy(hardenedMode = enabled)) },
            onBack = { go(Destination.SETTINGS) },
        )
        Screen.GUARD_SETUP, Screen.PAUSED_APPS, Screen.PICTURE_APPS, Screen.ALLY, Screen.ALLY_GATE ->
            GuardScreens(screen, state, viewModel)
        Screen.PRAYER_SETTINGS, Screen.QIBLA, Screen.CITY -> PrayerScreens(screen, viewModel)
        else -> HeartScreens(screen, viewModel)
    }
}

@Composable
private fun GuardScreens(screen: Screen, state: SabrUiState, viewModel: MainViewModel) {
    val guard = state.settings.guard
    val isCodeWrong by viewModel.allyGate.isCodeWrong.collectAsStateWithLifecycle()
    val onBack = { viewModel.navigate(Destination.GUARD) }
    when (screen) {
        Screen.GUARD_SETUP -> GuardSetupScreen(isAllowed = state.isGuardAllowed, onBack = onBack)
        Screen.PAUSED_APPS -> PausedAppsScreen(
            chosen = guard.pausedApps,
            onSave = {
                viewModel.navigate(Destination.GUARD)
                viewModel.changeGuard(guard.copy(pausedApps = it))
            },
            onBack = onBack,
        )
        Screen.PICTURE_APPS -> PictureAppsScreen(
            unchecked = guard.uncheckedApps,
            onSave = {
                viewModel.navigate(Destination.GUARD)
                viewModel.changeGuard(guard.copy(uncheckedApps = it))
            },
            onBack = onBack,
        )
        Screen.ALLY -> AllyScreen(
            hasAlly = state.settings.allyLock != null,
            onSetCode = viewModel::setAlly,
            onRemove = { viewModel.setAlly(null) },
            onBack = onBack,
        )
        else -> AllyGateScreen(
            isWrong = isCodeWrong,
            onCode = viewModel.allyGate::useCode,
            onLongWait = viewModel.allyGate::startLongWait,
            onBack = { viewModel.navigate(Destination.HOME) },
        )
    }
}

@Composable
private fun PrayerScreens(screen: Screen, viewModel: MainViewModel, companion: CompanionViewModel = viewModel()) {
    val settings by companion.prayers.settings.collectAsStateWithLifecycle()
    val prayer = settings
    when {
        screen == Screen.CITY -> CityScreen(
            companion.prayers,
            onPick = {
                companion.pickCity(it)
                viewModel.leaveCityPicker()
            },
            onBack = viewModel::leaveCityPicker,
        )
        prayer != null && screen == Screen.PRAYER_SETTINGS ->
            PrayerSettingsScreen(prayer, onSave = companion.prayers::save, onNavigate = viewModel::navigate)
        prayer != null && screen == Screen.QIBLA ->
            QiblaScreen(
                prayer.city,
                PrayerCalculator(prayer).qiblaDegrees,
                onBack = { viewModel.navigate(Destination.PRAYER) },
            )
    }
}

@Composable
private fun HeartScreens(screen: Screen, viewModel: MainViewModel, companion: CompanionViewModel = viewModel()) {
    val journey by companion.journey.collectAsStateWithLifecycle()
    val onBack = { viewModel.navigate(Destination.HEART) }
    when (screen) {
        Screen.CALM -> CalmScreen(
            reflections = companion.reflections,
            intention = journey.intention,
            onOvercame = {
                companion.record(MomentKind.OVERCAME)
                viewModel.navigate(Destination.HOME)
            },
            onDone = { viewModel.navigate(Destination.HOME) },
        )
        Screen.TAWBAH -> TawbahScreen(companion.reflections, onDone = { trigger ->
            companion.record(MomentKind.SLIPPED, trigger)
            onBack()
        }, onBack = onBack)
        Screen.ADHKAR -> AdhkarScreen(companion.reflections, onBack = onBack)
        else -> JourneyScreen(journey, companion::saveIntention, companion::eraseJourney, onBack = onBack)
    }
}
