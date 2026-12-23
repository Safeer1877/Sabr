package app.sabr.core.prayer

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** A date in the Umm al-Qura calendar. Local moon sighting can differ by a day. */
data class HijriDate(val year: Int, val month: Int, val day: Int) {
    val isRamadan: Boolean get() = month == RAMADAN

    companion object {
        private const val RAMADAN = 9

        fun of(date: LocalDate, adjustDays: Int = 0): HijriDate {
            val hijri = HijrahDate.from(date.plusDays(adjustDays.toLong()))
            return HijriDate(
                year = hijri.get(ChronoField.YEAR),
                month = hijri.get(ChronoField.MONTH_OF_YEAR),
                day = hijri.get(ChronoField.DAY_OF_MONTH),
            )
        }
    }
}
