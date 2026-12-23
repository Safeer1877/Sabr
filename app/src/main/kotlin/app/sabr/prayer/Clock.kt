package app.sabr.prayer

import android.content.Context
import android.text.BidiFormatter
import android.text.format.DateFormat
import android.view.View
import java.time.Instant
import java.util.Date

/** The time of day the way this phone writes it, kept in one piece inside right-to-left text. */
fun Context.clock(at: Instant): String {
    val isRightToLeft = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    return BidiFormatter.getInstance(isRightToLeft).unicodeWrap(DateFormat.getTimeFormat(this).format(Date.from(at)))
}
