package app.sabr.hardened

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager
import androidx.core.content.getSystemService
import app.sabr.system.BypassApp
import app.sabr.system.BypassAppDetector

class HardenedModeController(private val context: Context, private val bypassApps: BypassAppDetector) {

    private val policyManager: DevicePolicyManager? = context.getSystemService()
    private val admin = ComponentName(context, SabrDeviceAdminReceiver::class.java)

    val isDeviceOwner: Boolean get() = policyManager?.isDeviceOwnerApp(context.packageName) == true

    fun enforce(): Boolean {
        val manager = policyManager?.takeIf { isDeviceOwner } ?: return false
        return runCatching {
            manager.setAlwaysOnVpnPackage(admin, context.packageName, false)
            restrictions().forEach { manager.addUserRestriction(admin, it) }
            manager.setUninstallBlocked(admin, context.packageName, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.setUserControlDisabledPackages(admin, listOf(context.packageName))
            }
            manager.setPackagesSuspended(admin, bypassPackages(installedOnly = true), true)
        }.isSuccess
    }

    fun release(): Boolean {
        val manager = policyManager?.takeIf { isDeviceOwner } ?: return false
        return runCatching {
            manager.setPackagesSuspended(admin, bypassPackages(installedOnly = false), false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.setUserControlDisabledPackages(admin, emptyList())
            }
            manager.setUninstallBlocked(admin, context.packageName, false)
            restrictions().forEach { manager.clearUserRestriction(admin, it) }
            manager.setAlwaysOnVpnPackage(admin, null, false)
            relinquishDeviceOwner(manager)
        }.isSuccess
    }

    @Suppress("DEPRECATION")
    private fun relinquishDeviceOwner(manager: DevicePolicyManager) = manager.clearDeviceOwnerApp(context.packageName)

    private fun bypassPackages(installedOnly: Boolean): Array<String> {
        val apps = if (installedOnly) bypassApps.installed() else BypassApp.entries
        return apps.map(BypassApp::packageName).toTypedArray()
    }

    @Suppress("DEPRECATION")
    private fun workProfileRestriction(): String = UserManager.DISALLOW_ADD_MANAGED_PROFILE

    private fun restrictions(): List<String> = buildList {
        add(UserManager.DISALLOW_FACTORY_RESET)
        add(UserManager.DISALLOW_SAFE_BOOT)
        add(UserManager.DISALLOW_ADD_USER)
        add(workProfileRestriction())
        add(UserManager.DISALLOW_CONFIG_VPN)
        add(UserManager.DISALLOW_DEBUGGING_FEATURES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
        // Apps in Android 15's Private Space run outside this profile's VPN.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            add(UserManager.DISALLOW_ADD_PRIVATE_PROFILE)
        }
    }
}
