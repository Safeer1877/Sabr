package app.sabr.ui

import android.content.Context
import androidx.core.content.edit

/**
 * Remembers the light, dark or phone-setting choice. It is a look-and-feel preference only, so it
 * lives apart from the signed protection settings and changing it never needs the countdown.
 */
class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(): ThemeMode = prefs.getString(KEY_MODE, null)
        ?.let { saved -> ThemeMode.entries.firstOrNull { it.name == saved } }
        ?: ThemeMode.SYSTEM

    fun save(mode: ThemeMode) = prefs.edit { putString(KEY_MODE, mode.name) }

    private companion object {
        const val FILE = "sabr_appearance"
        const val KEY_MODE = "theme_mode"
    }
}
