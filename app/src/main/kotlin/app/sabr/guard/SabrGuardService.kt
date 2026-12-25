package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import app.sabr.appContainer
import app.sabr.system.ServiceEvent

/**
 * Sabr's eyes inside apps, and only if the user turns it on. It closes endless short videos, checks
 * the address in a browser, covers explicit pictures and lets chosen apps rest at prayer time and at
 * night. Everything is decided on the phone and forgotten at once: nothing on the screen is stored,
 * logged or sent (invariant P1).
 */
class SabrGuardService : AccessibilityService() {

    private var engine: GuardEngine? = null

    override fun onServiceConnected() {
        engine?.stop()
        engine = GuardEngine(this, appContainer)
        appContainer.guardStatus.update { it.copy(isConnected = true) }
        appContainer.events.record(ServiceEvent.GUARD_CONNECTED)
        appContainer.notifier.hideGuardOff()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        engine?.onEvent(event)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        val running = engine ?: return
        engine = null
        running.stop()
        appContainer.guardStatus.update { it.copy(isConnected = false) }
        appContainer.events.record(ServiceEvent.GUARD_DISCONNECTED)
        sayIfSwitchedOff()
    }

    /** Someone switched Guard off in Android's settings while it still had work to do (invariant S3). */
    private fun sayIfSwitchedOff() {
        val settings = appContainer.protection.currentProtection().settings
        val isNeeded = settings.isOn && settings.guard.isAnythingOn
        if (isNeeded && !appContainer.guardStatus.isAllowed()) appContainer.notifier.showGuardOff()
    }
}
