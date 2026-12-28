package app.sabr.guard

import android.content.Context
import androidx.core.content.edit

/**
 * Says when Guard was switched off in Android while it still had work to do (invariant S3). A force-stop
 * ends Sabr before it can speak, so it is written down that Guard was on, and the next start says it.
 */
class GuardWatch(
    context: Context,
    private val isNeeded: () -> Boolean,
    private val isAllowed: () -> Boolean,
    private val say: () -> Unit,
) {

    private val prefs = context.getSharedPreferences("sabr_guard_watch", Context.MODE_PRIVATE)

    fun onConnected() = prefs.edit { putBoolean(WAS_ON, true) }

    @Synchronized
    fun tellIfSwitchedOff() {
        if (isAllowed() || !prefs.getBoolean(WAS_ON, false)) return
        prefs.edit { putBoolean(WAS_ON, false) }
        if (isNeeded()) say()
    }

    private companion object {
        const val WAS_ON = "was_on"
    }
}
