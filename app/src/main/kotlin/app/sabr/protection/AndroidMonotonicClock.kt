package app.sabr.protection

import android.content.ContentResolver
import android.os.SystemClock
import android.provider.Settings
import app.sabr.core.cooldown.MonotonicClock
import app.sabr.core.cooldown.MonotonicInstant

class AndroidMonotonicClock(private val contentResolver: ContentResolver) : MonotonicClock {
    override fun now(): MonotonicInstant = MonotonicInstant(
        elapsedMillis = SystemClock.elapsedRealtime(),
        bootCount = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, UNKNOWN_BOOT_COUNT),
    )

    private companion object {
        const val UNKNOWN_BOOT_COUNT = -1
    }
}
