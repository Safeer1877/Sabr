package app.sabr.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.core.protection.Streak
import app.sabr.ui.MainActivity

class ProtectionNotifier(private val context: Context) {

    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
            .apply {
                description = context.getString(R.string.notification_channel_description)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        val alerts = NotificationChannel(
            ALERT_CHANNEL_ID,
            context.getString(R.string.notification_alert_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService<NotificationManager>()?.createNotificationChannels(listOf(channel, alerts))
    }

    fun statusNotification(dayNumber: Int): Notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_focus)
        .setContentTitle(context.getString(R.string.notification_title))
        .setContentText(context.resources.getQuantityString(R.plurals.notification_day, dayNumber, dayNumber))
        .setContentIntent(openApp())
        .setOngoing(true)
        .setSilent(true)
        .setShowWhen(false)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    /** Says the lasting notice again, if it is there. */
    fun speakAgain(protectedSinceEpochMillis: Long) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        if (manager.activeNotifications.none { it.id == STATUS_NOTIFICATION_ID }) return
        val day = Streak.dayNumber(protectedSinceEpochMillis, System.currentTimeMillis())
        manager.notify(STATUS_NOTIFICATION_ID, statusNotification(day))
    }

    fun showRevoked() = showAlert(R.string.notification_revoked_title, R.string.notification_revoked_text)

    fun showRearmed() = showAlert(R.string.notification_rearmed_title, R.string.notification_rearmed_text)

    fun showGuardOff() = showAlert(
        R.string.notification_guard_off_title,
        R.string.notification_guard_off_text,
        GUARD_NOTIFICATION_ID,
    )

    /** It is back on, so the warning has nothing to say any more. */
    fun hideGuardOff() {
        context.getSystemService<NotificationManager>()?.cancel(GUARD_NOTIFICATION_ID)
    }

    private fun showAlert(title: Int, text: Int, id: Int = REVOKED_NOTIFICATION_ID) {
        if (!context.canNotify()) return
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_focus)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(text))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        context.getSystemService<NotificationManager>()?.notify(id, notification)
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val STATUS_NOTIFICATION_ID = 1
        private const val REVOKED_NOTIFICATION_ID = 2

        /** The reminders have the two numbers in between. */
        private const val GUARD_NOTIFICATION_ID = 5

        /** Apart from the lasting notice, so that hiding that one does not hide a warning. */
        private const val ALERT_CHANNEL_ID = "alerts"
        const val CHANNEL_ID = "focus_status"
    }
}

fun Context.canNotify(): Boolean = NotificationManagerCompat.from(this).areNotificationsEnabled()
