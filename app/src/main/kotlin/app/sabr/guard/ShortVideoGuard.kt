package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import app.sabr.R
import app.sabr.core.guard.ShortVideoRules

/** Steps back out of Reels, Shorts and the like, and goes home if stepping back does not leave them. */
class ShortVideoGuard(
    private val service: AccessibilityService,
    private val main: Handler,
    private val currentRules: () -> ShortVideoRules,
) {

    private var lastClosedAt = 0L
    private var attempts = 0

    fun closeIfShown(root: AccessibilityNodeInfo, packageName: String): Boolean {
        val rules = currentRules()
        if (packageName !in rules.packages || !rules.matches(packageName, ScreenReader(root, packageName))) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastClosedAt < SETTLE_MILLIS) return true
        attempts = if (now - lastClosedAt < SAME_VISIT_MILLIS) attempts + 1 else 1
        lastClosedAt = now
        val isStuck = attempts >= ATTEMPTS_BEFORE_HOME || rules.isWholeApp(packageName)
        main.post {
            service.performGlobalAction(
                if (isStuck) AccessibilityService.GLOBAL_ACTION_HOME else AccessibilityService.GLOBAL_ACTION_BACK,
            )
            if (attempts == 1) Toast.makeText(service, R.string.guard_short_video_closed, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    private companion object {
        const val SETTLE_MILLIS = 800L
        const val SAME_VISIT_MILLIS = 3_000L
        const val ATTEMPTS_BEFORE_HOME = 3
    }
}
