package app.sabr.system

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import app.sabr.vpn.SabrVpnService

class ProtectionStarter(private val context: Context) {

    fun hasVpnConsent(): Boolean = VpnService.prepare(context) == null

    fun start() {
        ContextCompat.startForegroundService(context, serviceIntent(SabrVpnService.ACTION_START))
    }

    fun restart() {
        ContextCompat.startForegroundService(context, serviceIntent(SabrVpnService.ACTION_RESTART))
    }

    fun refreshStatus() {
        runCatching { context.startService(serviceIntent(SabrVpnService.ACTION_REFRESH_STATUS)) }
    }

    private fun serviceIntent(action: String): Intent = Intent(context, SabrVpnService::class.java).setAction(action)
}
