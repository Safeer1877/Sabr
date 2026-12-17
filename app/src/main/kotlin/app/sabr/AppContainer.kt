package app.sabr

import android.content.Context
import app.sabr.content.ReflectionLibrary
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val clock = AndroidMonotonicClock(context.contentResolver)
    val protection = ProtectionRepository(
        store = SharedPreferencesStateStore(context, SignedStateCodec(KeystoreStateSigner())),
        machine = ProtectionStateMachine(clock),
        wallClock = System::currentTimeMillis,
    )
    val filterRules = FilterRulesLoader(AndroidBlocklistAssets(context.assets))
    val vpnStatus = VpnStatusRegistry()
    val blockCounter = BlockCounter(context, System::currentTimeMillis)
    val events = EventLog(context, System::currentTimeMillis)
    val notifier = ProtectionNotifier(context)
    val starter = ProtectionStarter(context)
    val bypassApps = BypassAppDetector(context.packageManager)
    val hardenedMode = HardenedModeController(context, bypassApps)
    val health = DeviceHealthInspector(context, vpnStatus, bypassApps)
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

    private fun recordCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { events.record(ServiceEvent.CRASHED, "${thread.name}: ${error.summary()}") }
            previous?.uncaughtException(thread, error)
        }
    }
}
