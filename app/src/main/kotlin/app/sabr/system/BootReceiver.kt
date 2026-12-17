package app.sabr.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.sabr.appContainer

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val container = context.appContainer
        if (container.protection.shouldProtect() && container.starter.hasVpnConsent()) container.starter.start()
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}
