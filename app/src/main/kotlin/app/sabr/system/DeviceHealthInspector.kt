package app.sabr.system

import android.content.Context
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.sabr.vpn.VpnStatus

enum class SetupStep { ALWAYS_ON, BATTERY, NOTIFICATIONS }

enum class Problem { LOCKDOWN, PRIVATE_DNS, PROXY, BYPASS_APPS }

data class DeviceHealth(
    val pendingSteps: List<SetupStep> = emptyList(),
    val problems: List<Problem> = emptyList(),
    val bypassApps: List<String> = emptyList(),
)

class DeviceHealthInspector(private val context: Context, private val bypassApps: BypassAppDetector) {

    fun installedBypassApps(): List<String> = bypassApps.installed().map(BypassApp::displayName)

    fun inspect(status: VpnStatus, installedBypassApps: List<String>): DeviceHealth {
        val pending = buildList {
            if (status.isAlwaysOn == false) add(SetupStep.ALWAYS_ON)
            if (!isIgnoringBatteryOptimizations()) add(SetupStep.BATTERY)
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) add(SetupStep.NOTIFICATIONS)
        }
        val problems = buildList {
            if (status.isLockdown == true) add(Problem.LOCKDOWN)
            if (status.isRunning && status.hasPrivateDnsProvider == true) add(Problem.PRIVATE_DNS)
            if (status.isRunning && status.hasProxy == true) add(Problem.PROXY)
            if (installedBypassApps.isNotEmpty()) add(Problem.BYPASS_APPS)
        }
        return DeviceHealth(pending, problems, installedBypassApps)
    }

    private fun isIgnoringBatteryOptimizations(): Boolean =
        context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) == true
}
