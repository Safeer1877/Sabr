package app.sabr.prayer

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.sabr.core.prayer.AsrRule
import app.sabr.core.prayer.City
import app.sabr.core.prayer.CityDirectory
import app.sabr.core.prayer.MosqueTimes
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerMethod
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's city and prayer choices. They stay on the phone. */
class PrayerStore(private val context: Context) {

    private val preferences = context.getSharedPreferences("prayer", Context.MODE_PRIVATE)
    private val mutableSettings = MutableStateFlow(runCatching { preferences.read() }.getOrNull())
    val settings: StateFlow<PrayerSettings?> = mutableSettings.asStateFlow()
    private val mutableCalculator = MutableStateFlow(mutableSettings.value?.let(::PrayerCalculator))
    val calculator: StateFlow<PrayerCalculator?> = mutableCalculator.asStateFlow()

    /** Two megabytes of text, so call this off the main thread. */
    val cities: CityDirectory by lazy {
        CityDirectory(context.assets.open("prayer/cities.tsv").bufferedReader().use { it.readText() })
    }

    fun save(settings: PrayerSettings) {
        preferences.edit { write(settings) }
        mutableSettings.value = settings
        mutableCalculator.value = PrayerCalculator(settings)
    }

    private fun SharedPreferences.Editor.write(settings: PrayerSettings) {
        val city = settings.city
        putString(
            "city",
            listOf(city.name, city.countryCode, city.latitude, city.longitude, city.timeZone).joinToString("\t"),
        )
        putString("method", settings.method.name)
        putString("asr", settings.asrRule.name)
        putBoolean("remind", settings.remind)
        PrayerName.entries.forEach { putInt("adjust_$it", settings.adjustments[it] ?: 0) }
        PrayerName.entries.forEach { putInt("mosque_$it", settings.mosque.prayers[it] ?: UNKNOWN) }
        putInt("mosque_JUMUAH", settings.mosque.jumuah ?: UNKNOWN)
    }

    private fun SharedPreferences.read(): PrayerSettings? {
        val (name, country, position) = getString("city", null)?.split('\t', limit = CITY_PARTS) ?: return null
        val (latitude, longitude, zone) = position.split('\t')
        return PrayerSettings(
            city = City(name, country, latitude.toDouble(), longitude.toDouble(), zone),
            method = PrayerMethod.valueOf(getString("method", null) ?: PrayerMethod.forCountry(country).name),
            asrRule = AsrRule.valueOf(getString("asr", null) ?: AsrRule.forCountry(country).name),
            adjustments = PrayerName.entries.associateWith { getInt("adjust_$it", 0) }.filterValues { it != 0 },
            remind = getBoolean("remind", false),
            mosque = MosqueTimes(
                prayers = PrayerName.entries.associateWith { getInt("mosque_$it", UNKNOWN) }.filterValues { it in DAY },
                jumuah = getInt("mosque_JUMUAH", UNKNOWN).takeIf { it in DAY },
            ),
        )
    }

    private companion object {
        const val CITY_PARTS = 3
        const val UNKNOWN = -1
        val DAY = 0 until 1_440
    }
}
