package app.sabr.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.annotation.RawRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.core.prayer.PrayerName
import app.sabr.core.reminder.DailyReminder
import app.sabr.core.reminder.Reminder
import app.sabr.core.reminder.ReminderSettings
import app.sabr.core.reminder.ReminderSound
import app.sabr.prayer.clock
import app.sabr.prayer.label
import app.sabr.system.canNotify
import app.sabr.ui.Destination
import app.sabr.ui.MainActivity
import java.time.Duration

/**
 * Shows the reminders the user chose. Android ties a sound to a channel for good, so every sound has
 * its own channel, and only the one in use exists. A phone on silent stays silent: these are
 * notifications, not alarms.
 */
class ReminderNotifier(private val context: Context) {

    private val manager = context.getSystemService<NotificationManager>()

    fun showPrayer(prayer: Reminder.Prayer, settings: ReminderSettings) {
        val name = context.getString(prayer.time.label())
        val sound = soundFor(prayer.name, settings)
        val notice = notice(prayerChannel(sound, settings), Destination.PRAYER)
            .setContentTitle(context.getString(R.string.notification_prayer_title, name))
            .setContentText(
                prayer.time.mosqueAt?.let { context.getString(R.string.prayer_at_mosque, context.clock(it)) }
                    ?: context.getString(R.string.notification_prayer_text, context.clock(prayer.at)),
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setTimeoutAfter(PRAYER_STAYS.toMillis())
        if (sound == ReminderSound.ADHAN) {
            notice.addAction(0, context.getString(R.string.notification_adhan_stop), stopIntent())
        }
        show(PRAYER_ID, notice)
    }

    fun showBeforePrayer(reminder: Reminder.BeforePrayer) {
        val name = context.getString(reminder.time.label())
        val notice = notice(channel(BEFORE_CHANNEL, R.string.notification_before_channel, null), Destination.PRAYER)
            .setContentTitle(context.getString(R.string.notification_before_title, name, reminder.minutes))
            .setContentText(
                reminder.time.mosqueAt?.let { context.getString(R.string.prayer_at_mosque, context.clock(it)) },
            )
            .setSilent(true)
            .setTimeoutAfter(Duration.ofMinutes(reminder.minutes.toLong()).toMillis())
        show(PRAYER_ID, notice)
    }

    /** Whether it could be shown. All daily reminders share one place, so they never pile up. */
    fun showDaily(kind: DailyReminder): Boolean {
        val (title, text, page) = when (kind) {
            DailyReminder.MORNING_ADHKAR ->
                Triple(R.string.adhkar_morning, R.string.notification_adhkar_text, Destination.ADHKAR)
            DailyReminder.EVENING_ADHKAR ->
                Triple(R.string.adhkar_evening, R.string.notification_adhkar_text, Destination.ADHKAR)
            DailyReminder.MOMENT -> Triple(R.string.moment_title, R.string.notification_moment_text, Destination.MOMENT)
        }
        val notice = notice(channel(DAILY_CHANNEL, R.string.notification_daily_channel, R.raw.chime), page)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(text))
            .setTimeoutAfter(DAILY_STAYS.toMillis())
        return show(DAILY_ID, notice)
    }

    fun quiet() = NotificationManagerCompat.from(context).cancel(PRAYER_ID)

    /** The recordings are of the usual adhan, without the words that belong to Fajr, so Fajr has the soft sound. */
    private fun soundFor(prayer: PrayerName, settings: ReminderSettings): ReminderSound =
        if (prayer == PrayerName.FAJR && settings.sound == ReminderSound.ADHAN) ReminderSound.CHIME else settings.sound

    private fun prayerChannel(sound: ReminderSound, settings: ReminderSettings): String {
        val voice = AdhanVoice.of(settings.voice)
        val idOf = { kind: ReminderSound ->
            PRAYER_CHANNEL + (if (kind == ReminderSound.ADHAN) voice else kind).name.lowercase()
        }
        val used = PrayerName.entries.map { idOf(soundFor(it, settings)) }
        manager?.notificationChannels.orEmpty().map { it.id }
            .filter { it.startsWith(PRAYER_CHANNEL) && it !in used }
            .forEach { manager?.deleteNotificationChannel(it) }
        val id = idOf(sound)
        return when (sound) {
            ReminderSound.SILENT -> channel(id, R.string.notification_prayer_channel, null)
            ReminderSound.CHIME -> channel(id, R.string.notification_prayer_channel, R.raw.chime)
            ReminderSound.ADHAN -> channel(id, R.string.notification_adhan_channel, voice.sound)
        }
    }

    private fun channel(id: String, name: Int, @RawRes sound: Int?): String {
        val isQuiet = id == BEFORE_CHANNEL
        val importance = if (isQuiet) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH
        val channel = NotificationChannel(id, context.getString(name), importance)
        channel.setSound(sound?.let(::soundUri), attributes)
        channel.enableVibration(!isQuiet)
        channel.vibrationPattern = SOFT_PULSE
        channel.setShowBadge(false)
        manager?.createNotificationChannel(channel)
        return id
    }

    /** By name, because numbers of sounds change from one version of Sabr to the next. */
    private fun soundUri(@RawRes sound: Int): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath(context.resources.getResourceTypeName(sound))
        .appendPath(context.resources.getResourceEntryName(sound))
        .build()

    private fun notice(channel: String, opens: Destination) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_focus)
        .setAutoCancel(true)
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                opens.ordinal,
                MainActivity.openIntent(context, opens),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )

    private fun stopIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, QuietReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun show(id: Int, notice: NotificationCompat.Builder): Boolean {
        if (!context.canNotify()) return false
        manager?.notify(id, notice.build())
        return true
    }

    private companion object {
        const val PRAYER_ID = 3
        const val DAILY_ID = 4
        const val PRAYER_CHANNEL = "prayer_"
        const val BEFORE_CHANNEL = "before_prayer"
        const val DAILY_CHANNEL = "daily"
        val PRAYER_STAYS: Duration = Duration.ofMinutes(45)
        val DAILY_STAYS: Duration = Duration.ofHours(3)

        /** Two light taps. */
        val SOFT_PULSE = longArrayOf(0, 40, 140, 60)
        val attributes: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}
