@file:Suppress("MagicNumber") // Every number here is an angle or a margin that an authority publishes.

package app.sabr.core.prayer

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.PrayerAdjustments

/**
 * How far the sun is below the horizon when Fajr and Isha begin, and the minutes each authority adds to
 * be sure. `PrayerWorldTest` holds the results against the official calendars and an independent source.
 */
internal fun PrayerMethod.parameters(): CalculationParameters = when (this) {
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
    PrayerMethod.TURKEY -> angles(18.0, 17.0, PrayerAdjustments(0, -7, 5, 4, 7, 0))
    PrayerMethod.MALAYSIA -> angles(18.0, 18.0, PrayerAdjustments(2, -1, 2, 2, 2, 2))
    PrayerMethod.INDONESIA -> angles(20.0, 18.0, PrayerAdjustments(3, -3, 3, 3, 3, 3))
    PrayerMethod.MOROCCO -> angles(19.0, 17.0, PrayerAdjustments(0, 0, 5, 0, 5, 0))
    PrayerMethod.TUNISIA -> angles(18.0, 18.0)
    PrayerMethod.JORDAN -> angles(18.0, 18.0, PrayerAdjustments(0, 0, 0, 0, 5, 0))
    PrayerMethod.TEHRAN -> angles(17.7, 14.0)
    PrayerMethod.RUSSIA -> angles(16.0, 15.0)
    PrayerMethod.FRANCE -> angles(12.0, 12.0)
    PrayerMethod.PORTUGAL ->
        CalculationParameters(18.0, 80).withMethodAdjustments(PrayerAdjustments(0, 0, 5, 0, 3, 0))
}

/** Where Maghrib waits until the redness in the east has passed. */
internal val PrayerMethod.maghribAngle: Double? get() = if (this == PrayerMethod.TEHRAN) 4.5 else null

private fun angles(fajr: Double, isha: Double, margins: PrayerAdjustments = PrayerAdjustments()) =
    CalculationParameters(fajr, isha).withMethodAdjustments(margins)
