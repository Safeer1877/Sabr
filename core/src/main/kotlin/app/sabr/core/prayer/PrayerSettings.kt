package app.sabr.core.prayer

import java.time.Instant

enum class PrayerName(val isPrayer: Boolean = true) {
    FAJR,
    SUNRISE(isPrayer = false),
    DHUHR,
    ASR,
    MAGHRIB,
    ISHA,
}

data class PrayerTime(val name: PrayerName, val at: Instant)

/** The calculation conventions Sabr offers, named after the body that publishes each one. */
enum class PrayerMethod {
    MUSLIM_WORLD_LEAGUE,
    EGYPTIAN,
    KARACHI,
    UMM_AL_QURA,
    DUBAI,
    KUWAIT,
    QATAR,
    SINGAPORE,
    NORTH_AMERICA,
    MOONSIGHTING_COMMITTEE,
    TURKEY,
    ;

    companion object {
        /** The convention mosques in a country usually follow. The user can always change it. */
        fun forCountry(countryCode: String): PrayerMethod = when (countryCode.uppercase()) {
            "PK", "IN", "BD", "AF", "LK", "NP" -> KARACHI
            "SA", "YE" -> UMM_AL_QURA
            "EG", "SD", "LY", "SY", "LB", "IQ", "JO", "PS" -> EGYPTIAN
            "AE", "OM", "BH" -> DUBAI
            "KW" -> KUWAIT
            "QA" -> QATAR
            "SG", "MY", "ID", "BN", "TH", "PH" -> SINGAPORE
            "US", "CA" -> NORTH_AMERICA
            "TR" -> TURKEY
            else -> MUSLIM_WORLD_LEAGUE
        }
    }
}

/** When Asr begins: at one shadow length (most schools) or two (Hanafi). */
enum class AsrRule {
    STANDARD,
    HANAFI,
    ;

    companion object {
        fun forCountry(countryCode: String): AsrRule =
            if (countryCode.uppercase() in setOf("PK", "IN", "BD", "AF")) HANAFI else STANDARD
    }
}

data class City(
    val name: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timeZone: String,
)

data class PrayerSettings(
    val city: City,
    val method: PrayerMethod = PrayerMethod.forCountry(city.countryCode),
    val asrRule: AsrRule = AsrRule.forCountry(city.countryCode),
    /** Minutes to add or subtract so that a prayer matches the user's own mosque. */
    val adjustments: Map<PrayerName, Int> = emptyMap(),
    val remind: Boolean = false,
)
