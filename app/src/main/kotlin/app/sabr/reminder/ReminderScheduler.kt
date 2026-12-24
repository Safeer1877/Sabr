package app.sabr.reminder

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import app.sabr.appContainer
import app.sabr.core.practice.PracticeDay
import app.sabr.core.reminder.Courtesy
import app.sabr.core.reminder.DailyReminder
import app.sabr.core.reminder.Reminder
import app.sabr.core.reminder.ReminderPlan
import app.sabr.prayer.PrayerStore
import app.sabr.widget.SabrWidget
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Wakes Sabr for the next reminder, and at every prayer so that the widget moves on. */
class ReminderScheduler(
    private val context: Context,
    private val prayers: PrayerStore,
    private val reminders: ReminderStore,
    private val notifier: ReminderNotifier,
    private val today: () -> PracticeDay,
) {
    private val alarms = context.getSystemService<AlarmManager>()

    private fun plan() = ReminderPlan(reminders.settings.value, prayers.calculator.value, ZoneId.systemDefault())

    fun scheduleNext(now: Instant = Instant.now()) {
        val next = plan().next(now)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (next == null) alarms?.cancel(intent) else set(next.at.toEpochMilli(), intent)
    }

    /** Shows what has come due since the last time. After a long sleep only the last hours count. */
    fun remind(now: Instant = Instant.now()) {
        val earliest = now.minus(LOOK_BACK)
        val since = reminders.handledUntil?.takeIf { it.isAfter(earliest) && it.isBefore(now) } ?: earliest
        reminders.handledUntil = now
        plan().due(since, now).forEach { show(it, now) }
    }

    private fun show(reminder: Reminder, now: Instant) {
        val settings = reminders.settings.value
        val callsToPrayer = prayers.settings.value?.remind == true
        when (reminder) {
            is Reminder.Prayer ->
                if (callsToPrayer && reminder.name in settings.prayers && Courtesy.isInTime(reminder, now)) {
                    notifier.showPrayer(reminder, settings)
                }
            is Reminder.BeforePrayer ->
                if (callsToPrayer && Courtesy.isInTime(reminder, now)) notifier.showBeforePrayer(reminder)
            is Reminder.Daily -> if (reminders.courtesy.allows(reminder, now, isDone(reminder.kind))) {
                if (notifier.showDaily(reminder.kind)) reminders.shown()
            }
        }
    }

    private fun isDone(kind: DailyReminder): Boolean = when (kind) {
        DailyReminder.MORNING_ADHKAR -> today().hadMorning
        DailyReminder.EVENING_ADHKAR -> today().hadEvening
        DailyReminder.MOMENT -> today().hadMoment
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

    private companion object {
        val LOOK_BACK: Duration = Duration.ofHours(1)
    }
}

/** Runs when a reminder is due, and whenever the clock or time zone changes. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != null && intent.action !in clockChanges) return
        val container = context.appContainer
        val isDue = intent.action == null
        val pending = goAsync()
        container.applicationScope.launch {
            try {
                // A clock that was moved must not call to a prayer it only jumped over.
                if (isDue) container.reminderScheduler.remind() else container.reminders.handledUntil = Instant.now()
                container.reminderScheduler.scheduleNext()
                SabrWidget.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val clockChanges = setOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
