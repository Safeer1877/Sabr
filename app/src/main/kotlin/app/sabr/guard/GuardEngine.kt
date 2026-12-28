package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.getSystemService
import app.sabr.AppContainer
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.Hiccups
import app.sabr.core.guard.LookAgain
import app.sabr.core.protection.ProtectionSettings
import app.sabr.system.ServiceEvent
import app.sabr.system.summary

/**
 * Looks at the screen when it changes and applies the guard's rules in order: rest the app, close
 * short videos, check the page, cover pictures. Looking happens on one background thread; windows
 * are touched only on the main thread.
 */
class GuardEngine(private val service: AccessibilityService, private val container: AppContainer) {

    private val thread = HandlerThread("sabr-guard").apply { start() }
    private val worker = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val power = service.getSystemService<PowerManager>()
    private val pages = PageGuard(container)
    private val pageCover = PageCover(service)
    private val shield = if (ScreenCapture.isSupported) {
        ImageShield(service, container, worker, main, ::schedule)
    } else {
        null
    }
    private val shortVideos = ShortVideoGuard(service, main) { container.guardRules.shortVideos }
    private val rests = RestGuard(service, main, container.dayUse) { container.pauses.current(it) }
    private val door = DoorGuard(service, main)
    private val ignoredPackages = setOfNotNull(service.packageName, SYSTEM_UI, homePackage(service))
    private val check = Runnable(::runCheck)
    private var nextCheckAt = Long.MAX_VALUE
    private val hiccups = Hiccups()

    @Volatile
    private var isStopped = false

    @Volatile
    private var newPageAt = 0L

    fun onEvent(event: AccessibilityEvent) {
        probe("event type=${event.eventType} pkg=${event.packageName} win=${event.windowId} guarding=${settings().isGuarding}")
        if (!settings().isGuarding) return clear()
        val isNewScreen = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (isNewScreen || event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) newPageAt = SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) shield?.onScrolled(event.verticalDelta())
        if (isNewScreen && event.packageName != service.packageName) shield?.onNewScreen()
        schedule(if (isNewScreen) NEW_SCREEN_DELAY else CHANGE_DELAY)
    }

    fun stop() {
        isStopped = true
        clear()
        worker.post { shield?.close() }
        thread.quitSafely()
    }

    /** Runs a check within [delayMillis], or sooner if one is already due. Busy screens cannot starve it. */
    @Synchronized
    private fun schedule(delayMillis: Long) {
        val at = SystemClock.uptimeMillis() + delayMillis
        if (isStopped || nextCheckAt <= at) return
        worker.removeCallbacks(check)
        nextCheckAt = at
        worker.postAtTime(check, at)
    }

    private fun runCheck() {
        synchronized(this) { nextCheckAt = Long.MAX_VALUE }
        runCatching(::checkScreen).onFailure {
            container.events.record(ServiceEvent.GUARD_CHECK_FAILED, it.summary())
            schedule(AFTER_FAILURE_DELAY)
        }
    }

    private fun checkScreen() {
        val settings = settings()
        if (PROBE_LOOKS_AGAIN && settings.isGuarding) LookAgain.after(SystemClock.uptimeMillis() - newPageAt)?.let(::schedule)
        val root = service.rootInActiveWindow
        probe(
            "look root=${root?.packageName} win=${root?.windowId} visible=${root?.isVisibleToUser} children=${root?.childCount} " +
                "ids=${root?.findAccessibilityNodeInfosByViewId("app.sabr.test:id/stand_in_short_video")?.map { it.isVisibleToUser }} " +
                "texts=${root?.let { ScreenReader(it, "").texts() }} windows=${
                    service.windows.map { "${it.id}:${it.title}:a${it.isActive}:f${it.isFocused}:${it.root?.packageName}" }
                }",
        )
        if (settings.isGuarding && root == null) return onNothingSeen()
        hiccups.end()
        val packageName = root?.packageName?.toString()?.takeIf { it !in ignoredPackages }
        // Touching a cover makes Sabr's own overlay the active window. The page under it has not changed.
        if (root?.window?.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return
        if (!settings.isGuarding || root == null || packageName == null) {
            container.dayUse.onLeft()
            door.onLeft()
            clear()
            return
        }
        if (closeWhatIsNotWanted(root, packageName, settings.guard)) {
            clear()
            // Look again, in case the app is still there and stays silent.
            schedule(AFTER_CLOSING_DELAY)
            return
        }
        coverPage(root, packageName, settings)
        val checksPictures = settings.guard.checksPicturesIn(packageName)
        if (checksPictures) shield?.check(root, settings.guard.shieldLevel) else shield?.clear()
        if (power?.isInteractive == true && settings.guard.needsRegularChecks(packageName)) {
            schedule(shield?.takeIf { checksPictures }?.nextLook() ?: QUIET_DELAY)
        }
    }

    /** Android names no window for a moment while one opens, or when the phone is very busy. */
    private fun onNothingSeen() {
        if (power?.isInteractive != true) return clear()
        if (hiccups.isPassing()) return schedule(CHANGE_DELAY)
        clear()
        schedule(QUIET_DELAY)
    }

    private fun closeWhatIsNotWanted(root: AccessibilityNodeInfo, packageName: String, guard: GuardSettings): Boolean =
        guard.holdsDoor && door.closeIfAtDoor(root, packageName) ||
            rests.restIfDue(packageName, guard) ||
            guard.hideShortVideos && shortVideos.closeIfShown(root, packageName)

    private fun coverPage(root: AccessibilityNodeInfo, packageName: String, settings: ProtectionSettings) {
        val bar = container.guardRules.addressBars[packageName]?.let { ScreenReader(root, packageName).address(it) }
        val reason = bar?.let { pages.reasonToCover(it.text, settings) }
        val window = root.region()
        main.post {
            if (bar == null || reason == null) {
                pageCover.clear()
            } else {
                pageCover.show(PageCover.pageBeside(bar.region, window), reason)
            }
        }
    }

    /** Videos change without telling anyone, and a pause can begin while its app is open. */
    private fun GuardSettings.needsRegularChecks(packageName: String): Boolean =
        checksPicturesIn(packageName) || packageName in pausedApps

    private fun settings(): ProtectionSettings = container.protection.currentProtection().settings

    private val ProtectionSettings.isGuarding: Boolean get() = isOn && guard.isAnythingOn

    private fun probe(text: String) = android.util.Log.i("SabrProbe", text).let { }

    private fun clear() {
        shield?.clear()
        main.post { pageCover.clear() }
    }

    private fun AccessibilityEvent.verticalDelta(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && scrollDeltaY != UNKNOWN_DELTA) scrollDeltaY else 0

    private fun homePackage(context: Context): String? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.resolveActivity(home, 0)?.activityInfo?.packageName
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val UNKNOWN_DELTA = -1
        const val NEW_SCREEN_DELAY = 60L
        const val CHANGE_DELAY = 250L
        const val QUIET_DELAY = 5_000L
        const val AFTER_CLOSING_DELAY = 1_000L
        const val AFTER_FAILURE_DELAY = 2_000L
    }
}

private const val PROBE_LOOKS_AGAIN = false
