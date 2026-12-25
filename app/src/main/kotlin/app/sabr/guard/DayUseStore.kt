package app.sabr.guard

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import app.sabr.core.guard.DayCounter
import app.sabr.core.guard.DayUse
import java.time.Duration
import java.time.LocalDate

/** Remembers how long the chosen apps were open today. Only the sum is kept, never which app it was. */
class DayUseStore(context: Context) {

    private val preferences = context.getSharedPreferences("day_use", Context.MODE_PRIVATE)
    private val counter = DayCounter(read())
    private var saved = counter.use

    val usedToday: Duration
        @Synchronized get() = counter.usedOn(LocalDate.now())

    @Synchronized
    fun onSeen() {
        counter.onSeen(LocalDate.now(), SystemClock.elapsedRealtime())
        val use = counter.use
        if (use.day != saved.day || use.used - saved.used >= SAVE_EVERY) save(use)
    }

    @Synchronized
    fun onLeft() {
        counter.onLeft()
        if (counter.use != saved) save(counter.use)
    }

    private fun save(use: DayUse) {
        saved = use
        preferences.edit {
            putLong(DAY, use.day.toEpochDay())
            putLong(USED, use.used.toMillis())
        }
    }

    private fun read(): DayUse = DayUse(
        LocalDate.ofEpochDay(preferences.getLong(DAY, 0L)),
        Duration.ofMillis(preferences.getLong(USED, 0L)),
    )

    private companion object {
        const val DAY = "day"
        const val USED = "used"
        val SAVE_EVERY: Duration = Duration.ofSeconds(20)
    }
}
