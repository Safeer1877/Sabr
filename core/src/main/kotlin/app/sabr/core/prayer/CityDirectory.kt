package app.sabr.core.prayer

import java.text.Normalizer
import java.util.Locale

/**
 * The cities bundled with Sabr, so prayer times need neither the internet nor the location
 * permission. Each line is `name, other names (|), country, latitude, longitude, time zone`,
 * tab separated, largest city first.
 */
class CityDirectory private constructor(private val entries: List<Entry>) {

    val size: Int get() = entries.size

    fun search(query: String, limit: Int = DEFAULT_LIMIT): List<City> {
        val wanted = fold(query)
        if (wanted.isEmpty()) return emptyList()
        val starts = entries.asSequence().filter { entry -> entry.names.any { it.startsWith(wanted) } }
        val contains = entries.asSequence().filter { entry -> entry.names.any { " $wanted" in it } }
        return (starts + contains).distinct().take(limit).map { it.city }.toList()
    }

    /** The largest cities that share the phone's time zone: a good first guess to offer. */
    fun inTimeZone(zoneId: String, limit: Int = DEFAULT_LIMIT): List<City> =
        entries.asSequence().filter { it.city.timeZone == zoneId }.take(limit).map { it.city }.toList()

    private class Entry(val city: City, val names: List<String>)

    companion object {
        private const val DEFAULT_LIMIT = 8
        private const val FIELD_COUNT = 6
        private val marks = Regex("\\p{M}+")

        fun parse(lines: Sequence<String>): CityDirectory = CityDirectory(
            lines.filter { it.isNotBlank() && !it.startsWith("#") }.map(::entry).toList(),
        )

        private fun entry(line: String): Entry {
            val fields = line.split('\t')
            require(fields.size == FIELD_COUNT) { "Expected $FIELD_COUNT fields: $line" }
            val (name, others) = fields
            val (country, latitude, longitude) = fields.drop(2)
            return Entry(
                City(name, country, latitude.toDouble(), longitude.toDouble(), fields.last()),
                (listOf(name) + others.split('|')).map(::fold).filter { it.isNotEmpty() }.distinct(),
            )
        }

        /** Arabic, Urdu and Persian keyboards type different letters for the same sound; treat them as one. */
        private val sameLetters = mapOf(
            'ہ' to 'ه',
            'ھ' to 'ه',
            'ە' to 'ه',
            'ة' to 'ه',
            'ی' to 'ي',
            'ى' to 'ي',
            'ک' to 'ك',
        )

        private fun fold(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFKD)
            .replace(marks, "")
            .lowercase(Locale.ROOT)
            .map { sameLetters[it] ?: it }
            .joinToString("")
    }
}
