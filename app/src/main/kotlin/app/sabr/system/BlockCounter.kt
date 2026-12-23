package app.sabr.system

import android.content.Context
import androidx.core.content.edit
import app.sabr.core.filter.BlockListener
import app.sabr.core.filter.BlockReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class BlockCounter(context: Context, private val wallClock: () -> Long, private val writer: ScheduledExecutorService) : BlockListener {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val mutableToday = MutableStateFlow(readToday())
    val blockedToday: StateFlow<Int> = mutableToday.asStateFlow()
    private var isSaveDue = false
    private var countedDay = preferences.getLong(KEY_DAY, NO_DAY)

    @Synchronized
    override fun onBlocked(reason: BlockReason) {
        val day = today()
        val count = if (countedDay == day) mutableToday.value + 1 else 1
        countedDay = day
        mutableToday.value = count
        // A page can trigger dozens of blocked lookups. One write a few seconds later covers them all.
        if (!isSaveDue) {
            isSaveDue = true
            writer.schedule(::save, SAVE_DELAY_SECONDS, TimeUnit.SECONDS)
        }
    }

    @Synchronized
    private fun save() {
        isSaveDue = false
        preferences.edit {
            putLong(KEY_DAY, countedDay)
            putInt(KEY_COUNT, mutableToday.value)
        }
    }

    @Synchronized
    fun refresh() {
        if (countedDay != today()) mutableToday.value = 0
    }

    private fun readToday(): Int {
        val isToday = preferences.getLong(KEY_DAY, NO_DAY) == today()
        return if (isToday) preferences.getInt(KEY_COUNT, 0) else 0
    }

    private fun today(): Long = Instant.ofEpochMilli(
        wallClock(),
    ).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    private companion object {
        const val FILE_NAME = "daily_count"
        const val KEY_DAY = "day"
        const val KEY_COUNT = "count"
        const val SAVE_DELAY_SECONDS = 3L
        const val NO_DAY = -1L
    }
}
