package app.sabr.protection

import android.content.Context
import androidx.core.content.edit
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.Stars

/**
 * Keeps the stars that were earned before focus was last turned off. They only decorate the sky, so
 * they are not part of the signed protection settings, and losing them can never weaken anything.
 */
class StarStore(context: Context, private val wallClock: () -> Long) {

    private val prefs = context.getSharedPreferences("sabr_stars", Context.MODE_PRIVATE)

    fun total(settings: ProtectionSettings): Int = load().total(settings, wallClock())

    fun onReplaced(before: ProtectionSettings, after: ProtectionSettings) {
        val kept = load()
        val now = kept.afterChange(before, after, wallClock())
        if (now != kept) adopt(now)
    }

    /** Takes over the stars that were earned on another phone. */
    fun adopt(stars: Stars) = prefs.edit {
        putInt(KEY_DAYS, stars.bankedDays)
        putLong(KEY_UNTIL, stars.bankedUntilEpochMillis)
    }

    private fun load() = Stars(prefs.getInt(KEY_DAYS, 0), prefs.getLong(KEY_UNTIL, 0))

    private companion object {
        const val KEY_DAYS = "days"
        const val KEY_UNTIL = "until"
    }
}
