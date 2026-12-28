package app.sabr

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import app.sabr.content.BookLibrary
import app.sabr.content.ReaderStore
import app.sabr.content.ReflectionLibrary
import app.sabr.core.filter.SelfHealingFilterRules
import app.sabr.core.network.IpRoute
import app.sabr.core.protection.ProtectionStateMachine
import app.sabr.core.protection.SignedStateCodec
import app.sabr.filter.AndroidBlocklistAssets
import app.sabr.filter.FilterRulesLoader
import app.sabr.guard.DayUseStore
import app.sabr.guard.GuardRules
import app.sabr.guard.GuardStatusRegistry
import app.sabr.guard.GuardWatch
import app.sabr.guard.PauseController
import app.sabr.hardened.HardenedModeController
import app.sabr.journey.JourneyStore
import app.sabr.journey.PracticeStore
import app.sabr.journey.TasteStore
import app.sabr.move.Mover
import app.sabr.prayer.PrayerStore
import app.sabr.protection.AndroidMonotonicClock
import app.sabr.protection.KeystoreStateSigner
import app.sabr.protection.ProtectionRepository
import app.sabr.protection.SharedPreferencesStateStore
import app.sabr.protection.StarStore
import app.sabr.recitation.RecitationPlayer
import app.sabr.recitation.RecitationStore
import app.sabr.reminder.ReminderNotifier
import app.sabr.reminder.ReminderScheduler
import app.sabr.reminder.ReminderStore
import app.sabr.sound.BedPlayer
import app.sabr.system.BlockCounter
import app.sabr.system.BypassAppDetector
import app.sabr.system.DeviceHealthInspector
import app.sabr.system.EventLog
import app.sabr.system.ProtectionNotifier
import app.sabr.system.ProtectionStarter
import app.sabr.system.ProtectionTileService
import app.sabr.system.ServiceEvent
import app.sabr.system.summary
import app.sabr.vpn.VpnStatusRegistry
import app.sabr.widget.SabrWidget
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val vpnSessionDispatcher: CoroutineDispatcher = singleThread(VPN_SESSION_THREAD).asCoroutineDispatcher()
    private val diskWriter: ScheduledExecutorService = singleThread(DISK_WRITER_THREAD)
    val clock = AndroidMonotonicClock(context.contentResolver)
    val events = EventLog(context, System::currentTimeMillis, diskWriter)
    val stars = StarStore(context, System::currentTimeMillis)
    val protection = ProtectionRepository(
        store = SharedPreferencesStateStore(context, SignedStateCodec(KeystoreStateSigner())),
        machine = ProtectionStateMachine(clock),
        wallClock = System::currentTimeMillis,
        isDeviceOwner = { hardenedMode.isDeviceOwner },
        writer = diskWriter,
        onSaveFailed = { events.record(ServiceEvent.STATE_SAVE_FAILED, it.summary()) },
        onReplaced = stars::onReplaced,
    )
    private val filterRulesLoader = FilterRulesLoader(AndroidBlocklistAssets(context.assets))
    val filterRules = SelfHealingFilterRules(filterRulesLoader::load, SystemClock::elapsedRealtime)
    val resolverRoutes: List<IpRoute> by lazy { filterRulesLoader.resolverRoutes() }
    val vpnStatus = VpnStatusRegistry()
    val blockCounter = BlockCounter(context, System::currentTimeMillis, diskWriter)
    val notifier = ProtectionNotifier(context)

    /** Tests replace the rules to try the guard on a stand-in app. */
    @set:VisibleForTesting
    var guardRules: GuardRules = GuardRules(context.assets)
    val guardStatus = GuardStatusRegistry(context)
    val guardWatch = GuardWatch(
        context,
        isNeeded = { protection.currentProtection().settings.let { it.isOn && it.guard.isAnythingOn } },
        isAllowed = guardStatus::isAllowed,
        say = notifier::showGuardOff,
    )
    val prayers = PrayerStore(context)
    val reminders = ReminderStore(context)
    val reminderNotifier = ReminderNotifier(context)
    val reminderScheduler = ReminderScheduler(context, prayers, reminders, reminderNotifier) {
        practice.value.value.on(LocalDate.now().toEpochDay())
    }
    val dayUse = DayUseStore(context)
    val pauses = PauseController(prayers, dayUse, Instant::now)
    val journeys: JourneyStore by lazy {
        JourneyStore(context, diskWriter) { events.record(ServiceEvent.STATE_SAVE_FAILED, it.summary()) }
    }
    val practice: PracticeStore by lazy {
        PracticeStore(context, diskWriter) { events.record(ServiceEvent.STATE_SAVE_FAILED, it.summary()) }
    }
    val taste: TasteStore by lazy {
        TasteStore(context, diskWriter) { events.record(ServiceEvent.STATE_SAVE_FAILED, it.summary()) }
    }
    val starter = ProtectionStarter(context)
    val bypassApps = BypassAppDetector(context.packageManager)
    val hardenedMode = HardenedModeController(context, bypassApps)
    val health = DeviceHealthInspector(context, bypassApps, guardStatus)
    val reflections = ReflectionLibrary(context.assets)
    val books = BookLibrary(context, applicationScope)
    val reader = ReaderStore(context)
    val recitations = RecitationStore(context)
    val recitation: RecitationPlayer by lazy {
        RecitationPlayer(context, books, recitations, applicationScope) { reader.look.value.reciter }
    }

    val mover = Mover(context, this, System::currentTimeMillis)
    val bed: BedPlayer by lazy { BedPlayer(context, applicationScope) }

    fun onApplicationStarted() {
        recordCrashes()
        events.record(ServiceEvent.APP_STARTED)
        notifier.ensureChannel()
        applicationScope.launch { guardWatch.tellIfSwitchedOff() }
        protection.state
            .map { protection.currentProtection().settings }
            .distinctUntilChanged()
            .onEach { settings ->
                ProtectionTileService.requestRefresh(context)
                SabrWidget.refresh(context)
                if (settings.isOn && settings.hardenedMode) hardenedMode.enforce()
            }
            .launchIn(applicationScope)
        merge(prayers.settings, reminders.settings)
            .onEach {
                reminderScheduler.scheduleNext()
                SabrWidget.refresh(context)
            }
            .launchIn(applicationScope)
    }

    /** What stands outside the app says the same as before, in the new language. */
    fun onLanguageChanged() {
        notifier.ensureChannel()
        notifier.speakAgain(protection.currentProtection().settings.protectedSinceEpochMillis)
        ProtectionTileService.requestRefresh(context)
        SabrWidget.refresh(context)
    }

    private fun singleThread(name: String): ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor {
        Thread(
            it,
            name,
        )
    }

    private fun recordCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { events.recordBeforeProcessDies(ServiceEvent.CRASHED, "${thread.name}: ${error.summary()}") }
            previous?.uncaughtException(thread, error)
        }
    }

    private companion object {
        const val VPN_SESSION_THREAD = "sabr-vpn-session"
        const val DISK_WRITER_THREAD = "sabr-disk-writer"
    }
}
