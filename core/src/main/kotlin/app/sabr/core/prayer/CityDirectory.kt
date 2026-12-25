package app.sabr.core.prayer

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * The cities bundled with Sabr, so prayer times need neither the internet nor the location
 * permission. Each line is `name, spellings, country, latitude, longitude, time zone`, tab
 * separated, largest city first.
 *
 * Reading 30,000 cities one by one took a slow phone twenty seconds, so `scripts/build-cities.py`
 * folds the spellings beforehand and the text is searched as it is. Only the cities that are
 * found are taken apart.
 */
class CityDirectory(text: String) {

    private val text = text.substring(if (text.startsWith("#")) text.indexOf('\n') + 1 else 0)

    val size: Int get() = text.count { it == '\n' }

    fun search(query: String, limit: Int = DEFAULT_LIMIT): List<City> {
        val wanted = fold(query)
        if (wanted.isEmpty()) return emptyList()
        return (linesWith("|$wanted") + linesWith(" $wanted")).distinct().take(limit).map(::city).toList()
    }

    /** The largest cities that share the phone's time zone: a good first guess to offer. */
    fun inTimeZone(zoneId: String, limit: Int = DEFAULT_LIMIT): List<City> =
        linesWith("\t$zoneId\n").take(limit).map(::city).toList()

    /** The place someone at this point would name. Close by a large city wins over a village that is a little closer. */
    fun nearest(latitude: Double, longitude: Double): City? {
        val wide = cos(Math.toRadians(latitude))
        var best: Int? = null
        var least = Double.MAX_VALUE
        var start = 0
        var rank = 0
        while (start < text.length) {
            val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            val zone = text.lastIndexOf('\t', end - 1)
            val east = text.lastIndexOf('\t', zone - 1)
            val north = text.lastIndexOf('\t', east - 1)
            val up = text.substring(north + 1, east).toDouble() - latitude
            if (abs(up) < NEAR_DEGREES) {
                val across = (text.substring(east + 1, zone).toDouble() - longitude) * wide
                val far = hypot(up, across) + rank * SMALLER_IS_FARTHER
                if (far < least) {
                    least = far
                    best = start
                }
            }
            rank++
            start = end + 1
        }
        return best?.takeIf { least < NEAR_DEGREES }?.let(::city)
    }

    /** Where each line that contains [part] starts. */
    private fun linesWith(part: String): Sequence<Int> = sequence {
        var found = text.indexOf(part)
        while (found >= 0) {
            yield(text.lastIndexOf('\n', found) + 1)
            found = text.indexOf(part, text.indexOf('\n', found))
        }
    }

    private fun city(start: Int): City {
        val fields = text.substring(start, text.indexOf('\n', start)).split('\t')
        val (country, latitude, longitude) = fields.drop(2)
        return City(fields.first(), country, latitude.toDouble(), longitude.toDouble(), fields.last())
    }

    companion object {
        private const val DEFAULT_LIMIT = 8
        private const val NEAR_DEGREES = 2.0

        /** The list begins with the largest city, so its last village counts as some 30 km farther away. */
        private const val SMALLER_IS_FARTHER = 0.3 / 32_000
        private val marks = Regex("\\p{M}+")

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

        /** Must match `fold` in `scripts/build-cities.py`. */
        internal fun fold(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFKD)
            .replace(marks, "")
            .lowercase(Locale.ROOT)
            .map { sameLetters[it] ?: it }
            .joinToString("")
    }
}
