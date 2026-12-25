package app.sabr.prayer

import android.content.Context
import android.text.BidiFormatter
import android.text.format.DateFormat
import android.view.View
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date

/** The time of day the way this phone writes it, kept in one piece inside right-to-left text. */
fun Context.clock(at: Instant): String {
    val isRightToLeft = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    return BidiFormatter.getInstance(isRightToLeft).unicodeWrap(DateFormat.getTimeFormat(this).format(Date.from(at)))
}

/** The same for a time of day that belongs to no date, as minutes since midnight. */
fun Context.clock(minuteOfDay: Int): String =
    clock(
        LocalDate.now().atTime(
            LocalTime.MIDNIGHT.plusMinutes(minuteOfDay.toLong()),
        ).atZone(ZoneId.systemDefault()).toInstant(),
    )
