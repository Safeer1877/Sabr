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

/**
 * When a prayer begins, and when the user's own mosque prays it, if they have said so. On a Friday the
 * midday prayer is Jumu'ah. Its time begins with Dhuhr, but the sermon is when the mosque says it is.
 */
data class PrayerTime(
    val name: PrayerName,
    val at: Instant,
    val mosqueAt: Instant? = null,
    val isJumuah: Boolean = false,
) {
    /** What the day is arranged around: the start of the prayer, and on Fridays the sermon. */
    val moment: Instant get() = mosqueAt?.takeIf { isJumuah } ?: at

    /** When the user stands up to pray, as far as Sabr knows. */
    val prayedAt: Instant get() = mosqueAt ?: at
}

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
    MALAYSIA,
    INDONESIA,
    MOROCCO,
    TUNISIA,
    JORDAN,
    TEHRAN,
    RUSSIA,
    FRANCE,
    PORTUGAL,
    ;

    companion object {
        /** The convention mosques in a country usually follow. The user can always change it. */
        @Suppress("CyclomaticComplexMethod") // A plain list of countries.
        fun forCountry(countryCode: String): PrayerMethod = when (countryCode.uppercase()) {
            "PK", "IN", "BD", "AF", "LK", "NP" -> KARACHI
            "SA", "YE" -> UMM_AL_QURA
            "EG", "SD", "LY", "SY", "LB", "IQ", "PS" -> EGYPTIAN
            "AE", "OM", "BH" -> DUBAI
            "KW" -> KUWAIT
            "QA" -> QATAR
            "SG", "BN", "TH", "PH" -> SINGAPORE
            "US", "CA" -> NORTH_AMERICA
            "TR" -> TURKEY
            "MY" -> MALAYSIA
            "ID" -> INDONESIA
            "MA" -> MOROCCO
            "TN" -> TUNISIA
            "JO" -> JORDAN
            "IR" -> TEHRAN
            "RU" -> RUSSIA
            "PT" -> PORTUGAL
            else -> MUSLIM_WORLD_LEAGUE
        }
    }
}

/**
 * When the user's own mosque prays, as minutes since midnight on its clock. Maghrib moves with the sun
 * everywhere, so for it this is how many minutes after it begins.
 */
data class MosqueTimes(val prayers: Map<PrayerName, Int> = emptyMap(), val jumuah: Int? = null) {
    val isEmpty: Boolean get() = prayers.isEmpty() && jumuah == null

    companion object {
        const val JUMUAH_USUAL = 13 * 60 + 30
        val JUMUAH_CHOICES = listOf(13 * 60, 13 * 60 + 15, JUMUAH_USUAL, 13 * 60 + 45, 14 * 60)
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
    val mosque: MosqueTimes = MosqueTimes(),
)
