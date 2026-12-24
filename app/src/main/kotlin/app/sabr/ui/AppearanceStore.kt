package app.sabr.ui

import android.content.Context
import androidx.core.content.edit
import androidx.core.graphics.get
import app.sabr.core.window.Light
import app.sabr.core.window.Material

/** How the user wants Sabr to look. Never part of the signed protection settings. */
data class Look(
    val light: Light = Light.FAJR,
    /** The light changes through the day, with the prayers. */
    val followsSky: Boolean = false,
    /** What the number is made of. Null: whatever suits the light. */
    val material: Material? = null,
)

/**
 * Remembers the look, and the day the user last saw. It is a matter of taste only, so it lives apart
 * from the protection settings and changing it never needs the countdown.
 */
class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The number rolls from here to today the next time Sabr opens. */
    var lastSeenDay: Int
        get() = prefs.getInt(KEY_DAY, 0)
        set(value) = prefs.edit { putInt(KEY_DAY, value) }

    fun load(): Look {
        val light = Light.entries.firstOrNull { it.name == prefs.getString(KEY_LIGHT, null) } ?: return earlierChoice()
        return Look(
            light = light,
            followsSky = prefs.getBoolean(KEY_FOLLOWS, false),
            material = Material.entries.firstOrNull { it.name == prefs.getString(KEY_MATERIAL, null) },
        )
    }

    fun save(look: Look) = prefs.edit {
        putString(KEY_LIGHT, look.light.name)
        putBoolean(KEY_FOLLOWS, look.followsSky)
        putString(KEY_MATERIAL, look.material?.name)
    }

    /** Someone who chose light, dark or the phone's setting in an earlier Sabr keeps the nearest thing to it. */
    private fun earlierChoice(): Look = when (prefs.getString(KEY_EARLIER, null)) {
        "LIGHT" -> Look(Light.DUHA)
        "SYSTEM" -> Look(followsSky = true)
        else -> Look()
    }

    private companion object {
        const val FILE = "sabr_appearance"
        const val KEY_EARLIER = "theme_mode"
        const val KEY_LIGHT = "light"
        const val KEY_FOLLOWS = "follows_sky"
        const val KEY_MATERIAL = "material"
        const val KEY_DAY = "last_seen_day"
    }
}
