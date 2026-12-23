package app.sabr.prayer

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import app.sabr.appContainer
import app.sabr.core.prayer.PrayerName
import app.sabr.widget.SabrWidget
import java.time.Instant
import java.time.ZoneId

/** Wakes Sabr at the next prayer to remind the user and to move the widget on. */
class PrayerReminder(private val context: Context, private val store: PrayerStore) {

    private val alarms = context.getSystemService<AlarmManager>()

    fun scheduleNext(now: Instant = Instant.now()) {
        val next = store.calculator.value?.next(now, ZoneId.systemDefault())
        if (next == null) {
            alarms?.cancel(alarm(null))
            return
        }
        set(next.at.toEpochMilli(), alarm(next.name))
    }

    @SuppressLint("MissingPermission")
    private fun set(at: Long, intent: PendingIntent) {
        val manager = alarms ?: return
        val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canBeExact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun alarm(prayer: PrayerName?): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, PrayerAlarmReceiver::class.java).putExtra(PrayerAlarmReceiver.EXTRA_PRAYER, prayer?.name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Runs at a prayer time, and whenever the clock or time zone changes. */
class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != null && intent.action !in clockChanges) return
        val container = context.appContainer
        val prayer = PrayerName.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_PRAYER) }
        if (prayer != null && container.prayers.settings.value?.remind == true) container.notifier.showPrayer(prayer)
        container.prayerReminder.scheduleNext()
        SabrWidget.refresh(context)
    }

    companion object {
        const val EXTRA_PRAYER = "prayer"
        private val clockChanges = setOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
