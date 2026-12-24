package app.sabr.reminder

import android.content.Context
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import app.sabr.R
import app.sabr.core.prayer.PrayerName
import app.sabr.core.reminder.Courtesy
import app.sabr.core.reminder.DailyReminder
import app.sabr.core.reminder.ReminderSettings
import app.sabr.core.reminder.ReminderSound
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/** Who calls to prayer. Every recording is complete and free to share, see the credits. */
enum class AdhanVoice(@StringRes val label: Int, @RawRes val sound: Int) {
    AAQIB_AZEEZ(R.string.adhan_aaqib_azeez, R.raw.adhan_aaqib),
    ;

    companion object {
        fun of(name: String): AdhanVoice = entries.firstOrNull { it.name == name } ?: entries.first()
    }
}

/** What the user wants to be reminded of, and how they have answered so far. It stays on the phone. */
class ReminderStore(context: Context) {

    private val preferences = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val mutableSettings = MutableStateFlow(runCatching { read() }.getOrDefault(ReminderSettings()))
    val settings: StateFlow<ReminderSettings> = mutableSettings.asStateFlow()

    val courtesy: Courtesy
        get() = Courtesy(Instant.ofEpochMilli(preferences.getLong(OPENED, 0L)), preferences.getInt(UNANSWERED, 0))

    /** Up to where reminders have been dealt with, so that none is shown twice or forgotten. */
    var handledUntil: Instant?
        get() = preferences.getLong(HANDLED, 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli)
        set(value) = preferences.edit { putLong(HANDLED, value?.toEpochMilli() ?: 0L) }

    fun save(settings: ReminderSettings) {
        val sound = settings.sanitized()
        preferences.edit {
            putStringSet(PRAYERS, sound.prayers.mapTo(HashSet()) { it.name })
            putInt(BEFORE, sound.minutesBefore)
            putString(SOUND, sound.sound.name)
            putString(VOICE, sound.voice)
            DailyReminder.entries.forEach { putInt(DAILY + it.name, sound.daily[it] ?: OFF) }
        }
        mutableSettings.value = sound
    }

    /** The user is here, so what was not answered no longer counts. */
    fun opened() = preferences.edit {
        putLong(OPENED, System.currentTimeMillis())
        putInt(UNANSWERED, 0)
    }

    fun shown() = preferences.edit { putInt(UNANSWERED, courtesy.shown().unanswered) }

    private fun read(): ReminderSettings {
        val usual = ReminderSettings()
        return ReminderSettings(
            prayers = preferences.getStringSet(PRAYERS, null)
                ?.mapNotNullTo(LinkedHashSet()) { name -> PrayerName.entries.firstOrNull { it.name == name } }
                ?: usual.prayers,
            minutesBefore = preferences.getInt(BEFORE, 0),
            sound = ReminderSound.entries.firstOrNull { it.name == preferences.getString(SOUND, null) } ?: usual.sound,
            voice = preferences.getString(VOICE, null).orEmpty(),
            daily = DailyReminder.entries
                .associateWith { preferences.getInt(DAILY + it.name, OFF) }
                .filterValues { it != OFF },
        ).sanitized()
    }

    private companion object {
        const val PRAYERS = "prayers"
        const val BEFORE = "before"
        const val SOUND = "sound"
        const val VOICE = "voice"
        const val DAILY = "daily_"
        const val OPENED = "opened"
        const val UNANSWERED = "unanswered"
        const val HANDLED = "handled"
        const val OFF = -1
    }
}
