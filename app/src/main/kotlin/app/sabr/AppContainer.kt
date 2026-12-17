package app.sabr

import android.content.Context
import android.os.SystemClock
import app.sabr.content.ReflectionLibrary
import app.sabr.core.filter.SelfHealingFilterRules
import app.sabr.core.network.IpRoute
import app.sabr.core.protection.ProtectionStateMachine
import app.sabr.core.protection.SignedStateCodec
import app.sabr.filter.AndroidBlocklistAssets
import app.sabr.filter.FilterRulesLoader
import app.sabr.hardened.HardenedModeController
import app.sabr.protection.AndroidMonotonicClock
import app.sabr.protection.KeystoreStateSigner
import app.sabr.protection.ProtectionRepository
import app.sabr.protection.SharedPreferencesStateStore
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val vpnSessionDispatcher: CoroutineDispatcher = singleThread(VPN_SESSION_THREAD).asCoroutineDispatcher()
    private val diskWriter: Executor = singleThread(DISK_WRITER_THREAD)
    val clock = AndroidMonotonicClock(context.contentResolver)
    val events = EventLog(context, System::currentTimeMillis, diskWriter)
    val protection = ProtectionRepository(
        store = SharedPreferencesStateStore(context, SignedStateCodec(KeystoreStateSigner())),
        machine = ProtectionStateMachine(clock),
        wallClock = System::currentTimeMillis,
        isDeviceOwner = { hardenedMode.isDeviceOwner },
        writer = diskWriter,
        onSaveFailed = { events.record(ServiceEvent.STATE_SAVE_FAILED, it.summary()) },
    )
    private val filterRulesLoader = FilterRulesLoader(AndroidBlocklistAssets(context.assets))
    val filterRules = SelfHealingFilterRules(filterRulesLoader::load, SystemClock::elapsedRealtime)
    val resolverRoutes: List<IpRoute> by lazy { filterRulesLoader.resolverRoutes() }
    val vpnStatus = VpnStatusRegistry()
    val blockCounter = BlockCounter(context, System::currentTimeMillis, diskWriter)
    val notifier = ProtectionNotifier(context)
    val starter = ProtectionStarter(context)
    val bypassApps = BypassAppDetector(context.packageManager)
    val hardenedMode = HardenedModeController(context, bypassApps)
    val health = DeviceHealthInspector(context, bypassApps)
    val reflections = ReflectionLibrary(context.assets)

    fun onApplicationStarted() {
        recordCrashes()
        events.record(ServiceEvent.APP_STARTED)
        notifier.ensureChannel()
        protection.state
            .map { protection.currentProtection().settings }
            .distinctUntilChanged()
            .onEach { settings ->
                ProtectionTileService.requestRefresh(context)
                if (settings.isOn && settings.hardenedMode) hardenedMode.enforce()
            }
            .launchIn(applicationScope)
    }

    private fun singleThread(name: String): ExecutorService = Executors.newSingleThreadExecutor { Thread(it, name) }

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
