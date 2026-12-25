package app.sabr.ui.screens

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.sabr.prayer.clock

/** A time of day the user can change with the phone's own clock. */
@Composable
internal fun TimeRow(title: String, minuteOfDay: Int, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    SettingRow(
        title = title,
        detail = context.clock(minuteOfDay),
        onClick = { context.pickTime(minuteOfDay, onPick) },
        trailing = { Chevron() },
    )
}

internal fun Context.pickTime(minuteOfDay: Int, onPick: (Int) -> Unit) = TimePickerDialog(
    this,
    { _, hour, minute -> onPick(hour * MINUTES_PER_HOUR + minute) },
    minuteOfDay / MINUTES_PER_HOUR,
    minuteOfDay % MINUTES_PER_HOUR,
    DateFormat.is24HourFormat(this),
).show()

private const val MINUTES_PER_HOUR = 60
