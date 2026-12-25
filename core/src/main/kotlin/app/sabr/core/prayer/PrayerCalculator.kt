package app.sabr.core.prayer

import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.Qibla
import com.batoulapps.adhan.data.DateComponents
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.sign

/**
 * Prayer times, worked out on the phone with no network and no location permission. The astronomy
 * is Batoul Apps' widely used Adhan library; this class only chooses its settings.
 */
class PrayerCalculator(private val settings: PrayerSettings) {

    private val city = settings.city
    private val clock: ZoneId = runCatching { ZoneId.of(city.timeZone) }.getOrElse { ZoneId.systemDefault() }

    /** Degrees clockwise from true north to the Ka'bah. */
    val qiblaDegrees: Double get() = Qibla(Coordinates(city.latitude, city.longitude)).direction

    /** The day's times in order. */
    fun timesOn(date: LocalDate): List<PrayerTime> {
        val latitude = latitudeWithSun(date) ?: return emptyList()
        val begins = beginnings(date, latitude)
        val isFriday = date.dayOfWeek == DayOfWeek.FRIDAY
        return begins.entries.mapIndexed { index, (name, at) ->
            val isJumuah = isFriday && name == PrayerName.DHUHR
            // The last chance of a prayer is the start of the next. Isha has the night.
            val end = begins.values.elementAtOrNull(index + 1) ?: at.plus(LONGEST_ISHA)
            // A time that the season has overtaken would send someone to pray too early or too late.
            val mosqueAt = mosqueTime(name, date, at, isJumuah)?.takeIf { !it.isBefore(at) && it.isBefore(end) }
            PrayerTime(name, at, mosqueAt, isJumuah)
        }
    }

    /**
     * Near the poles the sun does not rise or set on some days. The prayers are then estimated by the
     * nearest place on the same meridian where it does, which is what most scholars there follow.
     */
    fun isEstimated(date: LocalDate): Boolean = latitudeWithSun(date) != city.latitude

    private fun latitudeWithSun(date: LocalDate): Double? = generateSequence(city.latitude) { latitude ->
        (abs(latitude) - LATITUDE_STEP).takeIf { it > 0 }?.let { it * sign(latitude) }
    }.firstOrNull { latitude ->
        // Where the sun only just shows itself, the prayers of the day run into each other.
        astronomy(date, latitude).run { listOfNotNull(fajr, sunrise, dhuhr, asr, maghrib, isha) }
            .let { it.size == PrayerName.entries.size && it == it.sorted() }
    }

    private fun beginnings(date: LocalDate, latitude: Double): Map<PrayerName, Instant> {
        val times = astronomy(date, latitude)
        val maghrib = settings.method.maghribAngle?.let { astronomy(date, latitude, isha = it).isha } ?: times.maghrib
        return PrayerName.entries.associateWith { name ->
            val moment = when (name) {
                PrayerName.FAJR -> times.fajr
                PrayerName.SUNRISE -> times.sunrise
                PrayerName.DHUHR -> times.dhuhr
                PrayerName.ASR -> times.asr
                PrayerName.MAGHRIB -> maghrib
                PrayerName.ISHA -> times.isha
            }
            // The library fills in the milliseconds of the moment it runs, so the same prayer would
            // differ from one call to the next. It already rounds to the minute; keep only that.
            moment.toInstant().truncatedTo(ChronoUnit.MINUTES)
                .plus(settings.adjustments[name]?.toLong() ?: 0L, ChronoUnit.MINUTES)
        }
    }

    private fun mosqueTime(name: PrayerName, date: LocalDate, at: Instant, isJumuah: Boolean): Instant? {
        val minute = (if (isJumuah) settings.mosque.jumuah else settings.mosque.prayers[name]) ?: return null
        if (name == PrayerName.MAGHRIB) return at.plus(minute.toLong(), ChronoUnit.MINUTES)
        // The minutes of a clock, not of a day: on the days when the clocks change they are not the same.
        return date.atTime(LocalTime.MIDNIGHT.plusMinutes(minute.toLong())).atZone(clock).toInstant()
    }

    /** Yesterday's to tomorrow's times, so that questions around midnight need no special case. */
    fun timesAround(now: Instant, zone: ZoneId): List<PrayerTime> {
        val today = now.atZone(zone).toLocalDate()
        return listOf(today.minusDays(1), today, today.plusDays(1)).flatMap(::timesOn).sortedBy { it.at }
    }

    fun next(now: Instant, zone: ZoneId): PrayerTime? =
        timesAround(now, zone).firstOrNull { it.name.isPrayer && it.moment.isAfter(now) }

    private fun astronomy(date: LocalDate, latitude: Double, isha: Double? = null): PrayerTimes {
        val parameters = settings.method.parameters().apply {
            madhab = if (settings.asrRule == AsrRule.HANAFI) Madhab.HANAFI else Madhab.SHAFI
            if (abs(latitude) >= HIGH_LATITUDE) highLatitudeRule = HighLatitudeRule.SEVENTH_OF_THE_NIGHT
            // Umm al-Qura sets Isha 90 minutes after Maghrib, and 120 minutes in Ramadan.
            if (settings.method == PrayerMethod.UMM_AL_QURA && HijriDate.of(date).isRamadan) {
                ishaInterval = RAMADAN_ISHA_INTERVAL
            }
            isha?.let { ishaAngle = it }
        }
        val day = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        return PrayerTimes(Coordinates(latitude, city.longitude), day, parameters)
    }

    private companion object {
        const val HIGH_LATITUDE = 48.0
        const val LATITUDE_STEP = 0.5
        const val RAMADAN_ISHA_INTERVAL = 120
        val LONGEST_ISHA: Duration = Duration.ofHours(6)
    }
}
