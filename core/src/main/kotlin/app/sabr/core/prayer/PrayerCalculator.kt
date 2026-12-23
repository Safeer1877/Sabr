package app.sabr.core.prayer

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.Qibla
import com.batoulapps.adhan.data.DateComponents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Prayer times, worked out on the phone with no network and no location permission. The astronomy
 * is Batoul Apps' widely used Adhan library; this class only chooses its settings.
 */
class PrayerCalculator(private val settings: PrayerSettings) {

    private val coordinates = Coordinates(settings.city.latitude, settings.city.longitude)

    /** Degrees clockwise from true north to the Ka'bah. */
    val qiblaDegrees: Double get() = Qibla(coordinates).direction

    /** The day's times in order. Empty where the sun does not rise or set that day (polar regions). */
    fun timesOn(date: LocalDate): List<PrayerTime> {
        val day = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        val times = PrayerTimes(coordinates, day, parameters(date))
        return PrayerName.entries.mapNotNull { name ->
            val moment = when (name) {
                PrayerName.FAJR -> times.fajr
                PrayerName.SUNRISE -> times.sunrise
                PrayerName.DHUHR -> times.dhuhr
                PrayerName.ASR -> times.asr
                PrayerName.MAGHRIB -> times.maghrib
                PrayerName.ISHA -> times.isha
            } ?: return@mapNotNull null
            // The library fills in the milliseconds of the moment it runs, so the same prayer would
            // differ from one call to the next. It already rounds to the minute; keep only that.
            val minute = moment.toInstant().truncatedTo(ChronoUnit.MINUTES)
            val adjusted = minute.plus(settings.adjustments[name]?.toLong() ?: 0L, ChronoUnit.MINUTES)
            PrayerTime(name, adjusted)
        }
    }

    /** Yesterday's to tomorrow's times, so that questions around midnight need no special case. */
    fun timesAround(now: Instant, zone: ZoneId): List<PrayerTime> {
        val today = now.atZone(zone).toLocalDate()
        return listOf(today.minusDays(1), today, today.plusDays(1)).flatMap(::timesOn).sortedBy { it.at }
    }

    fun next(now: Instant, zone: ZoneId): PrayerTime? =
        timesAround(now, zone).firstOrNull { it.name.isPrayer && it.at.isAfter(now) }

    private fun parameters(date: LocalDate): CalculationParameters = base().apply {
        madhab = if (settings.asrRule == AsrRule.HANAFI) Madhab.HANAFI else Madhab.SHAFI
        if (abs(settings.city.latitude) >= HIGH_LATITUDE) highLatitudeRule = HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        // Umm al-Qura sets Isha 90 minutes after Maghrib, and 120 minutes in Ramadan.
        if (settings.method == PrayerMethod.UMM_AL_QURA && HijriDate.of(date).isRamadan) ishaInterval = RAMADAN_ISHA_INTERVAL
    }

    private fun base(): CalculationParameters = when (settings.method) {
        PrayerMethod.MUSLIM_WORLD_LEAGUE -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
        PrayerMethod.EGYPTIAN -> CalculationMethod.EGYPTIAN.parameters
        PrayerMethod.KARACHI -> CalculationMethod.KARACHI.parameters
        PrayerMethod.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA.parameters
        PrayerMethod.DUBAI -> CalculationMethod.DUBAI.parameters
        PrayerMethod.KUWAIT -> CalculationMethod.KUWAIT.parameters
        PrayerMethod.QATAR -> CalculationMethod.QATAR.parameters
        PrayerMethod.SINGAPORE -> CalculationMethod.SINGAPORE.parameters
        PrayerMethod.NORTH_AMERICA -> CalculationMethod.NORTH_AMERICA.parameters
        PrayerMethod.MOONSIGHTING_COMMITTEE -> CalculationMethod.MOON_SIGHTING_COMMITTEE.parameters
        PrayerMethod.TURKEY -> CalculationParameters(TURKEY_FAJR_ANGLE, TURKEY_ISHA_ANGLE)
    }

    private companion object {
        const val HIGH_LATITUDE = 48.0
        const val TURKEY_FAJR_ANGLE = 18.0
        const val TURKEY_ISHA_ANGLE = 17.0
        const val RAMADAN_ISHA_INTERVAL = 120
    }
}
