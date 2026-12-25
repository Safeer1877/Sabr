package app.sabr.prayer

import app.sabr.R
import app.sabr.core.prayer.AsrRule
import app.sabr.core.prayer.PrayerMethod
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerTime

fun PrayerName.label(): Int = when (this) {
    PrayerName.FAJR -> R.string.prayer_fajr
    PrayerName.SUNRISE -> R.string.prayer_sunrise
    PrayerName.DHUHR -> R.string.prayer_dhuhr
    PrayerName.ASR -> R.string.prayer_asr
    PrayerName.MAGHRIB -> R.string.prayer_maghrib
    PrayerName.ISHA -> R.string.prayer_isha
}

/** On Fridays the midday prayer has its own name. */
fun PrayerTime.label(): Int = if (isJumuah) R.string.prayer_jumuah else name.label()

fun PrayerMethod.label(): Int = when (this) {
    PrayerMethod.MUSLIM_WORLD_LEAGUE -> R.string.method_mwl
    PrayerMethod.EGYPTIAN -> R.string.method_egyptian
    PrayerMethod.KARACHI -> R.string.method_karachi
    PrayerMethod.UMM_AL_QURA -> R.string.method_umm_al_qura
    PrayerMethod.DUBAI -> R.string.method_dubai
    PrayerMethod.KUWAIT -> R.string.method_kuwait
    PrayerMethod.QATAR -> R.string.method_qatar
    PrayerMethod.SINGAPORE -> R.string.method_singapore
    PrayerMethod.NORTH_AMERICA -> R.string.method_north_america
    PrayerMethod.MOONSIGHTING_COMMITTEE -> R.string.method_moonsighting
    PrayerMethod.TURKEY -> R.string.method_turkey
    PrayerMethod.MALAYSIA -> R.string.method_malaysia
    PrayerMethod.INDONESIA -> R.string.method_indonesia
    PrayerMethod.MOROCCO -> R.string.method_morocco
    PrayerMethod.TUNISIA -> R.string.method_tunisia
    PrayerMethod.JORDAN -> R.string.method_jordan
    PrayerMethod.TEHRAN -> R.string.method_tehran
    PrayerMethod.RUSSIA -> R.string.method_russia
    PrayerMethod.FRANCE -> R.string.method_france
    PrayerMethod.PORTUGAL -> R.string.method_portugal
}

fun AsrRule.label(): Int = when (this) {
    AsrRule.STANDARD -> R.string.asr_standard
    AsrRule.HANAFI -> R.string.asr_hanafi
}
