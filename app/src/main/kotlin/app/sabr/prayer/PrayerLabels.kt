package app.sabr.prayer

import app.sabr.R
import app.sabr.core.prayer.AsrRule
import app.sabr.core.prayer.PrayerMethod
import app.sabr.core.prayer.PrayerName

fun PrayerName.label(): Int = when (this) {
    PrayerName.FAJR -> R.string.prayer_fajr
    PrayerName.SUNRISE -> R.string.prayer_sunrise
    PrayerName.DHUHR -> R.string.prayer_dhuhr
    PrayerName.ASR -> R.string.prayer_asr
    PrayerName.MAGHRIB -> R.string.prayer_maghrib
    PrayerName.ISHA -> R.string.prayer_isha
}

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
}

fun AsrRule.label(): Int = when (this) {
    AsrRule.STANDARD -> R.string.asr_standard
    AsrRule.HANAFI -> R.string.asr_hanafi
}
