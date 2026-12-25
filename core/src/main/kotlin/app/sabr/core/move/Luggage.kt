package app.sabr.core.move

import app.sabr.core.feed.HadithTaste
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.journey.Journey
import app.sabr.core.practice.Practice
import app.sabr.core.prayer.AsrRule
import app.sabr.core.prayer.City
import app.sabr.core.prayer.MosqueTimes
import app.sabr.core.prayer.PrayerMethod
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.Stars
import java.util.Base64

/** Since when focus is on, null while it is off, and the stars there were when the file was written. */
data class Steadfast(val sinceMillis: Long?, val stars: Int, val writtenAtMillis: Long)

/**
 * Everything that is worth taking to another phone. What the user did and wrote is joined with what is
 * already there, so nothing gets lost on either side and opening the same file twice changes nothing.
 * Protection only ever becomes stronger by it (invariant S2).
 */
data class Luggage(
    val practice: Practice = Practice(),
    val journey: Journey = Journey(),
    val taste: HadithTaste = HadithTaste(),
    val steadfast: Steadfast = Steadfast(null, 0, 0),
    val prayer: PrayerSettings? = null,
    val waitMinutes: Int = 0,
    val guard: GuardSettings = GuardSettings(),
) {
    /** [mine] with whatever was stronger on the other phone. The door and unlocked sites stay a matter of this phone. */
    fun strengthen(mine: ProtectionSettings, nowMillis: Long): ProtectionSettings {
        val since = steadfast.sinceMillis?.takeIf { mine.isOn && it in 1..nowMillis }
        val own = mine.guard
        return mine.copy(
            protectedSinceEpochMillis = minOf(mine.protectedSinceEpochMillis, since ?: Long.MAX_VALUE),
            cooldownMinutes = maxOf(mine.cooldownMinutes, waitMinutes),
            guard = own.copy(
                hideShortVideos = own.hideShortVideos || guard.hideShortVideos,
                checkBrowsers = own.checkBrowsers || guard.checkBrowsers,
                shieldLevel = maxOf(own.shieldLevel, guard.shieldLevel),
                pausedApps = own.pausedApps + guard.pausedApps,
                pauseAtPrayer = own.pauseAtPrayer || guard.pauseAtPrayer,
                night = own.night ?: guard.night,
                dayMinutes = listOfNotNull(own.dayMinutes, guard.dayMinutes).minOrNull(),
            ).sanitized(),
        )
    }

    /** The stars of the other phone, which go on counting from when the file was written. Null if there are more here. */
    fun stars(mine: Int, nowMillis: Long): Stars? =
        Stars(steadfast.stars, steadfast.writtenAtMillis.coerceIn(0, nowMillis)).takeIf { steadfast.stars > mine }

    fun encode(): String = buildString {
        append(VERSION).append('\n')
        append("practice ${pack(practice.encode())}\n")
        append("journey ${pack(journey.encode())}\n")
        append("taste ${pack(taste.encode())}\n")
        append("steadfast ${steadfast.sinceMillis ?: 0} ${steadfast.stars} ${steadfast.writtenAtMillis}\n")
        append("wait $waitMinutes\n")
        prayer?.let { append("prayer ${it.fields().joinToString(" ")}\n") }
        append("guard ${guard.fields().joinToString(" ")}\n")
    }

    companion object {
        private const val VERSION = "sabr-move-1"
        private const val NONE = "-"
        private const val COORDINATES = 5
        private val encoder: Base64.Encoder = Base64.getEncoder()
        private val decoder: Base64.Decoder = Base64.getDecoder()

        /** Null for a text that Sabr did not write. A damaged line loses only what it held. */
        fun decode(text: String): Luggage? {
            val lines = text.lines()
            if (lines.first() != VERSION) return null
            return lines.drop(1).filter { it.isNotEmpty() }.fold(Luggage()) { luggage, line ->
                runCatching { luggage.with(line.substringBefore(' '), line.split(' ').drop(1)) }.getOrDefault(luggage)
            }
        }

        private fun Luggage.with(what: String, fields: List<String>): Luggage = when (what) {
            "practice" -> copy(practice = Practice.decode(unpack(fields[0])) ?: practice)
            "journey" -> copy(journey = Journey.decode(unpack(fields[0])) ?: journey)
            "taste" -> copy(taste = HadithTaste.decode(unpack(fields[0])) ?: taste)
            "steadfast" -> copy(
                steadfast = Steadfast(fields[0].toLong().takeIf { it > 0 }, fields[1].toInt(), fields[2].toLong()),
            )
            "wait" -> copy(waitMinutes = fields[0].toInt())
            "prayer" -> copy(prayer = prayer(fields))
            "guard" -> copy(guard = guard(fields))
            else -> this
        }

        private fun pack(text: String): String = encoder.encodeToString(text.toByteArray()).ifEmpty { NONE }

        private fun unpack(text: String): String = if (text == NONE) "" else String(decoder.decode(text))

        private fun PrayerSettings.fields(): List<String> = listOf(
            pack(listOf(city.name, city.countryCode, city.latitude, city.longitude, city.timeZone).joinToString("\t")),
            method.name,
            asrRule.name,
            numbers(PrayerName.entries.map { adjustments[it] }),
            numbers(PrayerName.entries.map { mosque.prayers[it] } + mosque.jumuah),
        )

        @Suppress("MagicNumber") // The places of the fields in a line.
        private fun prayer(fields: List<String>): PrayerSettings {
            val city = unpack(fields[0]).split('\t', limit = COORDINATES)
            val names = PrayerName.entries
            val adjustments = numbers(fields[3])
            val mosque = numbers(fields[4])
            return PrayerSettings(
                city = City(city[0], city[1], city[2].toDouble(), city[3].toDouble(), city[4]),
                method = PrayerMethod.valueOf(fields[1]),
                asrRule = AsrRule.valueOf(fields[2]),
                adjustments = names.byName(adjustments),
                mosque = MosqueTimes(names.byName(mosque), mosque[names.size]),
            )
        }

        private fun List<PrayerName>.byName(values: List<Int?>): Map<PrayerName, Int> =
            mapNotNull { name -> values[name.ordinal]?.let { name to it } }.toMap()

        private fun GuardSettings.fields(): List<String> = listOf(
            hideShortVideos.toString(),
            checkBrowsers.toString(),
            shieldLevel.name,
            pausedApps.joinToString(",").ifEmpty { NONE },
            pauseAtPrayer.toString(),
            numbers(listOf(night?.startMinute, night?.endMinute)),
            numbers(listOf(dayMinutes)),
        )

        @Suppress("MagicNumber") // The places of the fields in a line.
        private fun guard(fields: List<String>): GuardSettings {
            val (start, end) = numbers(fields[5])
            return GuardSettings(
                hideShortVideos = fields[0].toBooleanStrict(),
                checkBrowsers = fields[1].toBooleanStrict(),
                shieldLevel = ShieldLevel.valueOf(fields[2]),
                pausedApps = if (fields[3] == NONE) emptySet() else fields[3].split(',').toSet(),
                pauseAtPrayer = fields[4].toBooleanStrict(),
                night = if (start == null || end == null) null else NightWindow(start, end),
                dayMinutes = numbers(fields[6]).first(),
            ).sanitized()
        }

        private fun numbers(values: List<Int?>): String = values.joinToString(",") { it?.toString() ?: NONE }

        private fun numbers(text: String): List<Int?> = text.split(',').map { if (it == NONE) null else it.toInt() }
    }
}
