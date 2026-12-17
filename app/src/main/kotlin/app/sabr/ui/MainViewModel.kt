package app.sabr.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sabr.appContainer
import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.filter.Allowlist
import app.sabr.core.filter.FilterRules
import app.sabr.core.protection.ChangeOutcome
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.StoredState
import app.sabr.core.protection.Streak
import app.sabr.system.DeviceHealth
import app.sabr.system.OemBackgroundGuide
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

enum class Destination { HOME, COOLDOWN, CALM, HARDENED, DIAGNOSTICS, ALLOWLIST, SETTINGS, SETUP }

data class CooldownUi(val remainingMillis: Long, val completedFraction: Float, val isComplete: Boolean, val turnsOff: Boolean)

data class SabrUiState(
    val isOnboarded: Boolean,
    val isTampered: Boolean,
    val settings: ProtectionSettings,
    val dayNumber: Int,
    val blockedToday: Int,
    val isFilterReady: Boolean,
    val isProtectionRunning: Boolean,
    val health: DeviceHealth,
    val oemGuide: OemBackgroundGuide?,
    val isDeviceOwner: Boolean,
    val destination: Destination,
    val cooldown: CooldownUi?,
    val showAlwaysOnReminder: Boolean,
    val reminderMentionsLockdown: Boolean,
    val activationRequested: Boolean,
)

private data class LocalUiState(
    val destination: Destination = Destination.HOME,
    val health: DeviceHealth = DeviceHealth(),
    val resumedAt: Long = 0L,
    val showAlwaysOnReminder: Boolean = false,
    val reminderMentionsLockdown: Boolean = false,
    val activationRequested: Boolean = false,
    val isDeviceOwner: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    val reflections = container.reflections
    val events = container.events.events
    private val local = MutableStateFlow(LocalUiState(isDeviceOwner = container.hardenedMode.isDeviceOwner))
    private var installedBypassApps: List<String> = emptyList()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ticker = container.protection.state
        .map { container.protection.currentProtection().pendingChange != null }
        .distinctUntilChanged()
        .flatMapLatest { isCountingDown -> if (isCountingDown) everySecond() else flowOf(Unit) }

    init {
        container.vpnStatus.status
            .onEach { refreshHealth() }
            .launchIn(viewModelScope)
    }

    val uiState: StateFlow<SabrUiState> = combine(
        container.protection.state,
        container.vpnStatus.status,
        container.blockCounter.blockedToday,
        local,
        ticker,
    ) { stored, vpn, blocked, localState, _ ->
        val now = System.currentTimeMillis()
        val protection = container.protection.currentProtection()
        val cooldown = cooldownUi(protection.settings, protection.pendingChange?.target)
        SabrUiState(
            isOnboarded = stored !is StoredState.Missing,
            isTampered = stored is StoredState.Tampered,
            settings = protection.settings,
            dayNumber = Streak.dayNumber(protection.settings.protectedSinceEpochMillis, now),
            blockedToday = blocked,
            isFilterReady = vpn.isFilterReady,
            isProtectionRunning = vpn.isRunning,
            health = localState.health,
            oemGuide = OemBackgroundGuide.forThisDevice(),
            isDeviceOwner = localState.isDeviceOwner,
            destination = visibleDestination(localState.destination, cooldown),
            cooldown = cooldown,
            showAlwaysOnReminder = localState.showAlwaysOnReminder,
            reminderMentionsLockdown = localState.reminderMentionsLockdown,
            activationRequested = localState.activationRequested,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initialState())

    private fun everySecond() = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MILLIS)
        }
    }

    private fun refreshHealth() {
        local.value = local.value.copy(health = container.health.inspect(container.vpnStatus.status.value, installedBypassApps))
    }

    fun onResumed() {
        installedBypassApps = container.health.installedBypassApps()
        refreshHealth()
        container.blockCounter.refresh()
        if (container.protection.shouldProtect() && container.starter.hasVpnConsent()) container.starter.refreshStatus()
        local.value = local.value.copy(
            resumedAt = System.currentTimeMillis(),
            isDeviceOwner = container.hardenedMode.isDeviceOwner,
            destination = if (container.protection.progress() != null) Destination.COOLDOWN else local.value.destination,
        )
    }

    fun requestActivation() {
        local.value = local.value.copy(activationRequested = true)
    }

    fun onActivationHandled() {
        local.value = local.value.copy(activationRequested = false)
    }

    fun onVpnConsentGranted() {
        container.protection.turnOn()
        container.starter.start()
    }

    fun restartProtection() {
        container.starter.restart()
    }

    /**
     * Asks to unlock one site. Refused entries are reported back to the screen; an accepted one
     * goes through the same countdown as every other weakening.
     */
    fun requestAllowSite(input: String): Allowlist.Check {
        if (!container.filterRules.isReady) return Allowlist.Check.FilterNotReady
        val rules = container.filterRules.get() as? FilterRules.Ready ?: return Allowlist.Check.FilterNotReady
        val settings = container.protection.currentProtection().settings
        val check = Allowlist.check(input, settings.allowedHosts, rules)
        if (check is Allowlist.Check.Allowed) {
            requestChange(settings.copy(allowedHosts = settings.allowedHosts + check.host))
        }
        return check
    }

    fun removeAllowedSite(host: String) {
        val settings = container.protection.currentProtection().settings
        requestChange(settings.copy(allowedHosts = settings.allowedHosts - host))
    }

    fun requestTurnOff() = requestChange(container.protection.currentProtection().settings.copy(isOn = false))

    fun requestChange(target: ProtectionSettings) {
        val before = container.protection.currentProtection().settings
        when (container.protection.request(target)) {
            is ChangeOutcome.CooldownStarted -> navigate(Destination.COOLDOWN)
            is ChangeOutcome.Applied -> applyHardening(before, container.protection.currentProtection().settings)
        }
    }

    fun confirmCooldown() {
        val before = container.protection.currentProtection().settings
        val after = container.protection.completePending().settings
        applyHardening(before, after)
        val turnedOff = before.isOn && !after.isOn
        val status = container.vpnStatus.status.value
        local.value = local.value.copy(
            destination = Destination.HOME,
            showAlwaysOnReminder = turnedOff && status.isAlwaysOn != false,
            reminderMentionsLockdown = status.isLockdown == true,
        )
    }

    fun cancelCooldown() {
        container.protection.cancelPending()
        navigate(Destination.HOME)
    }

    fun dismissAlwaysOnReminder() {
        local.value = local.value.copy(showAlwaysOnReminder = false)
    }

    fun navigate(destination: Destination) {
        local.value = local.value.copy(destination = destination)
    }

    private fun applyHardening(before: ProtectionSettings, after: ProtectionSettings) {
        val wasHardened = before.isOn && before.hardenedMode
        val isHardened = after.isOn && after.hardenedMode
        when {
            isHardened -> container.hardenedMode.enforce()
            wasHardened -> container.hardenedMode.release()
        }
        local.value = local.value.copy(isDeviceOwner = container.hardenedMode.isDeviceOwner)
    }

    private fun visibleDestination(requested: Destination, cooldown: CooldownUi?): Destination =
        if (requested == Destination.COOLDOWN && cooldown == null) Destination.HOME else requested

    private fun cooldownUi(current: ProtectionSettings, target: ProtectionSettings?): CooldownUi? =
        when (val progress = container.protection.progress()) {
            null, CooldownProgress.Invalid -> null
            CooldownProgress.Complete -> CooldownUi(
                0,
                1f,
                isComplete = true,
                turnsOff = current.isOn && target?.isOn == false,
            )
            is CooldownProgress.Running -> CooldownUi(
                remainingMillis = progress.remainingMillis,
                completedFraction = progress.completedFraction,
                isComplete = false,
                turnsOff = current.isOn && target?.isOn == false,
            )
        }

    private fun initialState(): SabrUiState {
        val protection = container.protection.currentProtection()
        return SabrUiState(
            isOnboarded = container.protection.state.value !is StoredState.Missing,
            isTampered = container.protection.state.value is StoredState.Tampered,
            settings = protection.settings,
            dayNumber = Streak.dayNumber(protection.settings.protectedSinceEpochMillis, System.currentTimeMillis()),
            blockedToday = container.blockCounter.blockedToday.value,
            isFilterReady = container.vpnStatus.status.value.isFilterReady,
            isProtectionRunning = container.vpnStatus.status.value.isRunning,
            health = DeviceHealth(),
            oemGuide = OemBackgroundGuide.forThisDevice(),
            isDeviceOwner = local.value.isDeviceOwner,
            destination = Destination.HOME,
            cooldown = null,
            showAlwaysOnReminder = false,
            reminderMentionsLockdown = false,
            activationRequested = false,
        )
    }

    private companion object {
        const val TICK_MILLIS = 1_000L
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
