package app.sabr.ui

import android.app.Application
import androidx.core.graphics.get
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sabr.appContainer
import app.sabr.core.cooldown.CooldownProgress
import app.sabr.core.filter.Allowlist
import app.sabr.core.filter.FilterRules
import app.sabr.core.guard.GuardSettings
import app.sabr.core.protection.Beginning
import app.sabr.core.protection.ChangeOutcome
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.StoredState
import app.sabr.core.protection.Streak
import app.sabr.protection.ProtectionRepository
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
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

enum class Destination {
    HOME,
    GUARD,
    PRAYER,
    QURAN,
    HADITH,
    HEART,
    COOLDOWN,
    CALM,
    HARDENED,
    DIAGNOSTICS,
    CREDITS,
    ALLOWLIST,
    SETTINGS,
    STRENGTH,
    SETUP,
    GUARD_SETUP,
    PAUSED_APPS,
    PICTURE_APPS,
    ALLY,
    ALLY_GATE,
    CITY,
    PRAYER_SETTINGS,
    MOSQUE,
    REMINDERS,
    QIBLA,
    TAWBAH,
    ADHKAR,
    DHIKR,
    BEADS,
    JOURNEY,
    READER,
    WAY,
    TRANSLATIONS,
    RECITERS,
    FIND,
    ASK,
    FEED,
    KEPT,
    MOMENT,
    YEARS,
    MOVE,
}

data class CooldownUi(
    val remainingMillis: Long,
    val completedFraction: Float,
    val isComplete: Boolean,
    val turnsOff: Boolean,
    /** The 24 hour wait without the trusted person's code. It runs in the background. */
    val isLongWait: Boolean,
)

data class SabrUiState(
    val isOnboarded: Boolean,
    val isTampered: Boolean,
    val settings: ProtectionSettings,
    val dayNumber: Int,
    /** One for every day with focus on, ever. */
    val stars: Int,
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
    val isGuardAllowed: Boolean = false,
    val hasCity: Boolean = false,
    /** Filled in on the unlock page after "This is a mistake". Kept in memory only, until that page is left. */
    val siteToUnlock: String = "",
    /** How long the resting apps were open today. */
    val minutesUsedToday: Int = 0,
)

private data class LocalUiState(
    val destination: Destination = Destination.HOME,
    val health: DeviceHealth = DeviceHealth(),
    val resumedAt: Long = 0L,
    val showAlwaysOnReminder: Boolean = false,
    val reminderMentionsLockdown: Boolean = false,
    val activationRequested: Boolean = false,
    val isDeviceOwner: Boolean = false,
    /** From where the pages with more than one way in were opened. */
    val openedFrom: Map<Destination, Destination> = emptyMap(),
    val siteToUnlock: String = "",
)

private fun cooldownUi(state: ProtectionState, progress: CooldownProgress?): CooldownUi? {
    val pending = state.pendingChange ?: return null
    val turnsOff = state.settings.isOn && !pending.target.isOn
    val isLongWait = pending.session.isLongWait
    return when (progress) {
        null, CooldownProgress.Invalid -> null
        CooldownProgress.Complete -> CooldownUi(0, 1f, isComplete = true, turnsOff, isLongWait)
        is CooldownProgress.Running ->
            CooldownUi(
                progress.remainingMillis,
                progress.completedFraction,
                isComplete = false,
                turnsOff,
                isLongWait,
            )
    }
}

private const val TICK_MILLIS = 1_000L

private fun everySecond() = flow {
    while (true) {
        emit(Unit)
        delay(TICK_MILLIS)
    }
}

private fun ProtectionRepository.hasShortWait(): Boolean =
    progress() != null && currentProtection().pendingChange?.session?.isLongWait == false

private fun visibleDestination(requested: Destination, cooldown: CooldownUi?): Destination =
    if (requested == Destination.COOLDOWN && cooldown == null) Destination.HOME else requested

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    val reflections = container.reflections
    val events = container.events.events
    val allyGate = AllyGate(container.protection, viewModelScope, ::apply)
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
        merge(container.guardStatus.status, container.protection.state)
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
        val cooldown = cooldownUi(protection, container.protection.progress())
        SabrUiState(
            isOnboarded = stored !is StoredState.Missing,
            isTampered = stored is StoredState.Tampered,
            settings = protection.settings,
            dayNumber = Streak.dayNumber(protection.settings.protectedSinceEpochMillis, now),
            stars = container.stars.total(protection.settings),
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
            isGuardAllowed = container.guardStatus.isAllowed(),
            hasCity = container.prayers.settings.value != null,
            siteToUnlock = localState.siteToUnlock,
            minutesUsedToday = container.dayUse.usedToday.toMinutes().toInt(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initialState())

    private fun refreshHealth() {
        local.value = local.value.copy(
            health = container.health.inspect(
                container.vpnStatus.status.value,
                container.protection.currentProtection().settings.guard,
                installedBypassApps,
            ),
        )
    }

    fun onResumed() {
        installedBypassApps = container.health.installedBypassApps()
        refreshHealth()
        container.blockCounter.refresh()
        if (container.protection.shouldProtect() && container.starter.hasVpnConsent()) container.starter.refreshStatus()
        local.value = local.value.copy(
            resumedAt = System.currentTimeMillis(),
            isDeviceOwner = container.hardenedMode.isDeviceOwner,
            destination = when {
                container.protection.hasShortWait() -> Destination.COOLDOWN
                local.value.destination == Destination.COOLDOWN -> Destination.HOME
                else -> local.value.destination
            },
        )
    }

    fun setActivationRequested(isRequested: Boolean) {
        local.value = local.value.copy(activationRequested = isRequested)
    }

    /** What was chosen while turning protection on only ever makes it stronger, so it holds at once. */
    fun onVpnConsentGranted(beginning: Beginning? = null) {
        container.protection.turnOn()
        beginning?.let { apply(it.strengthen(container.protection.currentProtection().settings), allyAgreed = false) }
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

    fun requestTurnOff() = requestChange(container.protection.currentProtection().settings.copy(isOn = false))

    fun changeGuard(guard: GuardSettings) {
        requestChange(container.protection.currentProtection().settings.copy(guard = guard))
        if (guard.isAnythingOn && !container.guardStatus.isAllowed() && local.value.destination == Destination.GUARD) {
            navigate(Destination.GUARD_SETUP)
        }
    }

    fun setAlly(code: String?) {
        val settings = container.protection.currentProtection().settings
        if (code == null) {
            requestChange(settings.copy(allyLock = null))
        } else {
            allyGate.createLock(code) {
                requestChange(settings.copy(allyLock = it))
            }
        }
    }

    fun requestChange(target: ProtectionSettings) =
        if (allyGate.holds(target)) navigate(Destination.ALLY_GATE) else apply(target, allyAgreed = false)

    private fun apply(target: ProtectionSettings, allyAgreed: Boolean) {
        val before = container.protection.currentProtection().settings
        when (val outcome = container.protection.request(target, allyAgreed)) {
            is ChangeOutcome.CooldownStarted ->
                navigate(
                    if (outcome.state.pendingChange?.session?.isLongWait == true) Destination.GUARD else Destination.COOLDOWN,
                )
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
            destination = Destination.GUARD,
            showAlwaysOnReminder = turnedOff && status.isAlwaysOn != false,
            reminderMentionsLockdown = status.isLockdown == true,
        )
    }

    fun cancelCooldown(next: Destination = Destination.GUARD) {
        container.protection.cancelPending()
        navigate(next)
    }

    fun dismissAlwaysOnReminder() {
        local.value = local.value.copy(showAlwaysOnReminder = false)
    }

    fun navigate(destination: Destination) {
        val before = local.value
        val from = before.destination
        val isWayIn = from in waysIn[destination].orEmpty()
        local.value = before.copy(
            destination = destination,
            openedFrom = if (isWayIn) before.openedFrom + (destination to from) else before.openedFrom,
            siteToUnlock = "",
        )
    }

    fun openUnlock(site: String) {
        navigate(Destination.ALLOWLIST)
        local.value = local.value.copy(siteToUnlock = site.take(MAX_HOST_LENGTH))
    }

    /** Whether the city is chosen for the sake of the reminders. */
    val isCityForReminders: Boolean get() = local.value.openedFrom[Destination.CITY] == Destination.REMINDERS

    /** Back to where [page] was opened from, or else to the first of its ways in. */
    fun leave(page: Destination) = navigate(local.value.openedFrom[page] ?: waysIn.getValue(page).first())

    private fun applyHardening(before: ProtectionSettings, after: ProtectionSettings) {
        val wasHardened = before.isOn && before.hardenedMode
        val isHardened = after.isOn && after.hardenedMode
        when {
            isHardened -> container.hardenedMode.enforce()
            wasHardened -> container.hardenedMode.release()
        }
        local.value = local.value.copy(isDeviceOwner = container.hardenedMode.isDeviceOwner)
    }

    private fun initialState(): SabrUiState {
        val protection = container.protection.currentProtection()
        return SabrUiState(
            isOnboarded = container.protection.state.value !is StoredState.Missing,
            isTampered = container.protection.state.value is StoredState.Tampered,
            settings = protection.settings,
            dayNumber = Streak.dayNumber(protection.settings.protectedSinceEpochMillis, System.currentTimeMillis()),
            stars = container.stars.total(protection.settings),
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
        /** The pages that can be opened from more than one other page, with the usual way in first. */
        val waysIn = mapOf(
            Destination.SETTINGS to
                listOf(Destination.HOME, Destination.PRAYER, Destination.QURAN, Destination.HADITH, Destination.HEART),
            Destination.GUARD to listOf(Destination.SETTINGS, Destination.HOME),
            Destination.GUARD_SETUP to listOf(Destination.GUARD),
            Destination.MOSQUE to listOf(Destination.PRAYER, Destination.PRAYER_SETTINGS),
            Destination.REMINDERS to listOf(Destination.PRAYER, Destination.SETTINGS),
            Destination.ADHKAR to listOf(Destination.HEART, Destination.HOME),
            Destination.BEADS to listOf(Destination.HEART),
            Destination.DHIKR to listOf(Destination.HEART, Destination.BEADS),
            Destination.YEARS to listOf(Destination.HOME, Destination.HEART),
            Destination.MOVE to listOf(Destination.SETTINGS, Destination.YEARS),
            Destination.CITY to
                listOf(Destination.PRAYER, Destination.PRAYER_SETTINGS, Destination.REMINDERS, Destination.GUARD),
        )
        const val MAX_HOST_LENGTH = 253
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
