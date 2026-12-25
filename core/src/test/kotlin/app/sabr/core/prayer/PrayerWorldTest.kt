package app.sabr.core.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Holds Sabr's times against ones that others worked out: the official calendars of Turkey, Malaysia and
 * Indonesia, and AlAdhan for 45 cities on every continent, through all seasons.
 */
class PrayerWorldTest {

    private class Reference(line: String) {
        private val fields = line.split('\t')
        val source = fields[5]
        val city = City(fields[0], fields[1], fields[2].toDouble(), fields[3].toDouble(), fields[4])
        val date: LocalDate = LocalDate.parse(fields[6])
        val times = PrayerName.entries.associateWith { LocalTime.parse(fields[7 + it.ordinal]) }

        /** How many minutes later Sabr is, for every prayer. */
        fun differences(method: PrayerMethod): Map<PrayerName, Long> =
            PrayerCalculator(PrayerSettings(city, method)).timesOn(date).associate { time ->
                val ours = time.at.atZone(ZoneId.of(city.timeZone)).toLocalTime()
                val minutes = Duration.between(times[time.name], ours).toMinutes()
                time.name to (minutes + HALF_DAY).mod(2 * HALF_DAY) - HALF_DAY
            }
    }

    private val references = javaClass.getResource("/prayer/world.tsv")!!.readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }.map(::Reference)

    @Test
    fun `the list covers the world`() {
        assertTrue(references.size > 240)
        assertTrue(references.map { it.city.countryCode }.distinct().size >= 40)
    }

    @Test
    fun `official calendars agree to within two minutes`() = references.filter { it.source != "aladhan" }.forEach {
        it.differences(PrayerMethod.forCountry(it.city.countryCode)).forEach { (name, minutes) ->
            assertTrue("${it.city.name} ${it.date} $name $minutes", abs(minutes) <= 2)
        }
    }

    @Test
    fun `an independent source agrees everywhere`() = references.filter { it.source == "aladhan" }.forEach {
        // It reckons with 12 degrees for France, which Sabr offers but does not choose by itself.
        val method = if (it.city.countryCode == "FR") {
            PrayerMethod.FRANCE
        } else {
            PrayerMethod.forCountry(
                it.city.countryCode,
            )
        }
        it.differences(method).filterKeys { name -> name != PrayerName.ASR }.forEach { (name, minutes) ->
            // Dubai's own calendar moves sunrise by three minutes.
            val allowed = if (method == PrayerMethod.DUBAI) 3 else 1
            assertTrue("${it.city.name} ${it.date} $name $minutes", abs(minutes) <= allowed)
        }
    }

    /**
     * That source takes the sun's height at the wrong hour for Asr and is up to six minutes off in the
     * north. These were worked out from a full ephemeris instead.
     */
    @Test
    fun `asr begins when the shadow has grown by one length`() = listOf(
        "Oslo 2026-01-09 13:26:26",
        "Oslo 2026-03-20 15:31:04",
        "Oslo 2026-09-25 16:10:07",
        "Kazan 2026-01-09 13:16:22",
        "Kazan 2026-09-25 14:43:41",
        "Makkah 2026-03-20 15:52:59",
        "Makkah 2026-09-25 15:36:46",
        "Toronto 2026-09-25 16:30:14",
    ).map { it.split(' ') }.forEach { (name, date, time) ->
        val city = references.first { it.city.name == name }.city
        val asr = PrayerCalculator(
            PrayerSettings(city),
        ).timesOn(LocalDate.parse(date)).first { it.name == PrayerName.ASR }
        val seconds = Duration.between(
            LocalTime.parse(time),
            asr.at.atZone(ZoneId.of(city.timeZone)).toLocalTime(),
        ).seconds
        assertTrue("$name $date $seconds", abs(seconds) <= 120)
    }

    @Test
    fun `every country has a method and every method can be reckoned with`() {
        PrayerMethod.entries.forEach { method ->
            val makkah = City("Makkah", "SA", 21.4225, 39.8262, "Asia/Riyadh")
            val times = PrayerCalculator(PrayerSettings(makkah, method)).timesOn(LocalDate.of(2026, 1, 9))
            assertEquals("$method", times.sortedBy { it.at }.map { it.name }, PrayerName.entries)
        }
    }

    private companion object {
        const val HALF_DAY = 720L
    }
}
