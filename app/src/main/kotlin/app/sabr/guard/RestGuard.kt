package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.SystemClock
import android.widget.Toast
import app.sabr.R
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.Pause
import java.time.Duration

/**
 * Opens the rest screen over an app that should rest now. On a slow phone that screen takes seconds
 * to draw, and the app under it still counts as open, so Sabr waits before it tries again.
 */
class RestGuard(
    private val service: AccessibilityService,
    private val main: Handler,
    private val dayUse: DayUseStore,
    private val currentPause: (GuardSettings) -> Pause?,
) {

    private var lastRestedAt = -SAME_VISIT_MILLIS
    private var hasSaid = false

    fun restIfDue(packageName: String, guard: GuardSettings): Boolean {
        if (packageName !in guard.pausedApps) {
            dayUse.onLeft()
            return false
        }
        val pause = currentPause(guard)
        if (pause == null) {
            dayUse.onSeen()
            guard.dayMinutes?.let(::sayWhenAlmostOver)
            return false
        }
        dayUse.onLeft()
        val now = SystemClock.elapsedRealtime()
        val sinceLast = now - lastRestedAt
        if (sinceLast < SETTLE_MILLIS) return true
        lastRestedAt = now
        // Still open after the first try, as in split screen. Home closes that, and then the reason follows.
        val isStuck = sinceLast < SAME_VISIT_MILLIS
        if (isStuck) main.post { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) }
        main.postDelayed(
            { service.startActivity(PauseActivity.intent(service, pause)) },
            if (isStuck) HOME_MILLIS else 0,
        )
        return true
    }

    /** Nobody likes to be interrupted in the middle of a sentence. */
    private fun sayWhenAlmostOver(minutes: Int) {
        val left = Duration.ofMinutes(minutes.toLong()) - dayUse.usedToday
        val isAlmostOver = left <= NOTICE_BEFORE
        if (isAlmostOver && !hasSaid) {
            main.post { Toast.makeText(service, R.string.guard_day_almost, Toast.LENGTH_LONG).show() }
        }
        hasSaid = isAlmostOver
    }

    private companion object {
        const val SETTLE_MILLIS = 4_000L
        const val SAME_VISIT_MILLIS = 10_000L
        const val HOME_MILLIS = 700L
        val NOTICE_BEFORE: Duration = Duration.ofMinutes(1)
    }
}
