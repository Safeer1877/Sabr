package app.sabr.system

import android.content.Context
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.sabr.vpn.VpnStatus
import app.sabr.vpn.VpnStatusRegistry

enum class HealthCheck { ALWAYS_ON, LOCKDOWN, BATTERY, NOTIFICATIONS, PRIVATE_DNS, PROXY, BYPASS_APPS }

enum class HealthState { OK, ATTENTION, UNKNOWN }

data class HealthFinding(val check: HealthCheck, val state: HealthState, val detail: List<String> = emptyList())

class DeviceHealthInspector(
    private val context: Context,
    private val vpnStatus: VpnStatusRegistry,
    private val bypassApps: BypassAppDetector,
) {

    fun inspect(): List<HealthFinding> {
        val status = vpnStatus.status.value
        val installedBypassApps = bypassApps.installed().map(BypassApp::displayName)
        return listOf(
            HealthFinding(HealthCheck.ALWAYS_ON, fromFlag(status.isAlwaysOn)),
            HealthFinding(HealthCheck.LOCKDOWN, fromFlag(status.isLockdown)),
            HealthFinding(HealthCheck.BATTERY, fromFlag(isIgnoringBatteryOptimizations())),
            HealthFinding(
                HealthCheck.NOTIFICATIONS,
                fromFlag(NotificationManagerCompat.from(context).areNotificationsEnabled()),
            ),
            HealthFinding(HealthCheck.PRIVATE_DNS, fromProblem(status.hasPrivateDnsProvider, status)),
            HealthFinding(HealthCheck.PROXY, fromProblem(status.hasProxy, status)),
            HealthFinding(
                HealthCheck.BYPASS_APPS,
                if (installedBypassApps.isEmpty()) HealthState.OK else HealthState.ATTENTION,
                installedBypassApps,
            ),
        )
    }

    private fun isIgnoringBatteryOptimizations(): Boolean =
        context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) == true

    private fun fromFlag(isHealthy: Boolean?): HealthState = when (isHealthy) {
        true -> HealthState.OK
        false -> HealthState.ATTENTION
        null -> HealthState.UNKNOWN
    }

    private fun fromProblem(hasProblem: Boolean?, status: VpnStatus): HealthState =
        if (!status.isRunning) HealthState.UNKNOWN else fromFlag(hasProblem?.not())
}
