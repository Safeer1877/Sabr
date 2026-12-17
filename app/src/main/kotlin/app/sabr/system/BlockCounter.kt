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
import java.util.concurrent.Executor

class BlockCounter(context: Context, private val wallClock: () -> Long, private val writer: Executor) : BlockListener {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val mutableToday = MutableStateFlow(readToday())
    val blockedToday: StateFlow<Int> = mutableToday.asStateFlow()
    private var countedDay = preferences.getLong(KEY_DAY, NO_DAY)

    @Synchronized
    override fun onBlocked(reason: BlockReason) {
        val day = today()
        val count = if (countedDay == day) mutableToday.value + 1 else 1
        countedDay = day
        mutableToday.value = count
        writer.execute {
            preferences.edit(commit = true) {
                putLong(KEY_DAY, day)
                putInt(KEY_COUNT, count)
            }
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
        const val NO_DAY = -1L
    }
}
