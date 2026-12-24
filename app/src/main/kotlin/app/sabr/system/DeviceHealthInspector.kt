package app.sabr.system

import android.content.Context
import android.os.PowerManager
import androidx.core.content.getSystemService
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.ShieldLevel
import app.sabr.guard.GuardStatusRegistry
import app.sabr.vpn.VpnStatus

/** In the order they are asked for: first what is one tap, last what needs a way through the settings. */
enum class SetupStep { NOTIFICATIONS, BATTERY, GUARD, ALWAYS_ON }

enum class Problem { LOCKDOWN, PRIVATE_DNS, PROXY, BYPASS_APPS, SHIELD_FAILED }

data class DeviceHealth(
    val pendingSteps: List<SetupStep> = emptyList(),
    val problems: List<Problem> = emptyList(),
    val bypassApps: List<String> = emptyList(),
)

class DeviceHealthInspector(
    private val context: Context,
    private val bypassApps: BypassAppDetector,
    private val guardStatus: GuardStatusRegistry,
) {

    fun installedBypassApps(): List<String> = bypassApps.installed().map(BypassApp::displayName)

    fun inspect(status: VpnStatus, guard: GuardSettings, installedBypassApps: List<String>): DeviceHealth {
        val pending = buildList {
            if (!context.canNotify()) add(SetupStep.NOTIFICATIONS)
            if (!isIgnoringBatteryOptimizations()) add(SetupStep.BATTERY)
            if (guard.isAnythingOn && !isGuardWorking()) add(SetupStep.GUARD)
            if (status.isAlwaysOn == false) add(SetupStep.ALWAYS_ON)
        }
        val problems = buildList {
            if (status.isLockdown == true) add(Problem.LOCKDOWN)
            if (status.isRunning && status.hasPrivateDnsProvider == true) add(Problem.PRIVATE_DNS)
            if (status.isRunning && status.hasProxy == true) add(Problem.PROXY)
            if (installedBypassApps.isNotEmpty()) add(Problem.BYPASS_APPS)
            if (hasShieldFailed(guard)) add(Problem.SHIELD_FAILED)
        }
        return DeviceHealth(pending, problems, installedBypassApps)
    }

    private fun isGuardWorking(): Boolean = guardStatus.isAllowed() && guardStatus.status.value.isConnected

    private fun hasShieldFailed(guard: GuardSettings): Boolean =
        guard.shieldLevel != ShieldLevel.OFF && guardStatus.status.value.hasShieldFailed

    private fun isIgnoringBatteryOptimizations(): Boolean =
        context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) == true
}
