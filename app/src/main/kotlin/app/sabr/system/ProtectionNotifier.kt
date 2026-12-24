package app.sabr.system

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.core.prayer.PrayerName
import app.sabr.prayer.label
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
        val prayer = NotificationChannel(
            PRAYER_CHANNEL_ID,
            context.getString(R.string.notification_prayer_channel),
            NotificationManager.IMPORTANCE_HIGH,
        )
        val alerts = NotificationChannel(
            ALERT_CHANNEL_ID,
            context.getString(R.string.notification_alert_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService<NotificationManager>()?.createNotificationChannels(listOf(channel, prayer, alerts))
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

    fun showRevoked() = showAlert(R.string.notification_revoked_title, R.string.notification_revoked_text)

    fun showRearmed() = showAlert(R.string.notification_rearmed_title, R.string.notification_rearmed_text)

    /** A gentle reminder with the phone's own notification sound, on its own channel so it can be changed. */
    fun showPrayer(prayer: PrayerName) {
        val name = context.getString(prayer.label())
        showAlert(
            PRAYER_CHANNEL_ID,
            PRAYER_NOTIFICATION_ID,
            context.getString(R.string.notification_prayer_title, name),
            name,
        )
    }

    private fun showAlert(title: Int, text: Int) =
        showAlert(ALERT_CHANNEL_ID, REVOKED_NOTIFICATION_ID, context.getString(title), context.getString(text))

    private fun showAlert(channel: String, id: Int, title: String, text: String) {
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!canNotify) return
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_focus)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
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
        private const val PRAYER_NOTIFICATION_ID = 3
        private const val PRAYER_CHANNEL_ID = "prayer_times"

        /** Apart from the lasting notice, so that hiding that one does not hide a warning. */
        private const val ALERT_CHANNEL_ID = "alerts"
        const val CHANNEL_ID = "focus_status"
    }
}
