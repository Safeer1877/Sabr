package app.sabr.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.widget.RemoteViews
import app.sabr.R
import app.sabr.appContainer
import app.sabr.core.protection.Streak
import app.sabr.prayer.label
import app.sabr.ui.MainActivity
import java.time.Instant
import java.time.ZoneId
import java.util.Date

/** The home screen widget: the day of steadfastness and the next prayer. */
class SabrWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    private fun views(context: Context) = RemoteViews(context.packageName, R.layout.widget).apply {
        val settings = context.appContainer.protection.currentProtection().settings
        val day = Streak.dayNumber(settings.protectedSinceEpochMillis, System.currentTimeMillis())
        val next = context.appContainer.prayers.calculator.value?.next(Instant.now(), ZoneId.systemDefault())
        setTextViewText(
            R.id.widget_day,
            if (settings.isOn) {
                context.resources.getQuantityString(R.plurals.notification_day, day, day)
            } else {
                context.getString(R.string.home_status_off)
            },
        )
        setTextViewText(
            R.id.widget_prayer,
            next?.let { "${context.getString(it.name.label())}  ${DateFormat.getTimeFormat(context).format(Date.from(it.at))}" }
                ?: context.getString(R.string.widget_no_city),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        setOnClickPendingIntent(R.id.widget_root, open)
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, SabrWidget::class.java))
            if (ids.isNotEmpty()) SabrWidget().onUpdate(context, manager, ids)
        }
    }
}
