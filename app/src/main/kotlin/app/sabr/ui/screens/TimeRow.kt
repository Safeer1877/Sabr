package app.sabr.ui.screens

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.sabr.prayer.clock
import java.util.Calendar

/** A time of day the user can change with the phone's own clock. */
@Composable
internal fun TimeRow(title: String, minuteOfDay: Int, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val moment = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / MINUTES_PER_HOUR)
        set(Calendar.MINUTE, minuteOfDay % MINUTES_PER_HOUR)
    }
    SettingRow(
        title = title,
        detail = context.clock(moment.toInstant()),
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onPick(hour * MINUTES_PER_HOUR + minute) },
                minuteOfDay / MINUTES_PER_HOUR,
                minuteOfDay % MINUTES_PER_HOUR,
                DateFormat.is24HourFormat(context),
            ).show()
        },
        trailing = { Chevron() },
    )
}

private const val MINUTES_PER_HOUR = 60
