package app.sabr.content

import android.content.res.AssetManager
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice

/** A meaning in the languages Sabr speaks. Arabic readers need none, so it is null for them. */
data class Meaning(private val english: String, private val urdu: String = english) {
    fun inLanguage(language: String): String? = when (language) {
        "ar" -> null
        "ur" -> urdu
        else -> english
    }
}

data class Verse(val reference: String, val arabic: String, val meaning: Meaning)

data class Remembrance(val arabic: String, val transliteration: String, val meaning: Meaning) {
    /** Its name in the user's record. */
    val key: String = Practice.key(transliteration)
}

/** One morning or evening remembrance, said [times] times. */
data class Dhikr(
    val isForMorning: Boolean,
    val isForEvening: Boolean,
    val times: Int,
    val arabic: String,
    val transliteration: String,
    val meaning: Meaning,
    val source: String,
)

class ReflectionLibrary(private val assets: AssetManager) {

    val verses: List<Verse> by lazy {
        rows(VERSES_PATH, TRANSLATED_FIELDS).map { Verse(it[0], it[1], translated(it)) }
    }

    val remembrances: List<Remembrance> by lazy {
        rows(REMEMBRANCES_PATH, TRANSLATED_FIELDS).map { Remembrance(it[0], it[1], translated(it)) }
    }

    /** The remembrance that [dhikr] begins with, so that it counts in the same record. The longest one that fits. */
    fun remembranceIn(dhikr: Dhikr): Remembrance? =
        remembrances.filter { dhikr.arabic.letters().startsWith(it.arabic.letters()) }.maxByOrNull { it.arabic.length }

    /** Only the letters, because sources mark vowels differently. */
    private fun String.letters(): String = filter { it.isLetter() }.map { if (it in ALIFS) 'ا' else it }.joinToString(
        "",
    )

    fun at(place: BeadPlace): Remembrance = remembrances[place.remembrance % remembrances.size]

    val adhkar: List<Dhikr> by lazy {
        rows(ADHKAR_PATH, ADHKAR_FIELDS).map { fields ->
            val (time, times, arabic) = fields
            val (transliteration, meaning, source) = fields.takeLast(LAST_FIELDS)
            Dhikr(time != EVENING, time != MORNING, times.toInt(), arabic, transliteration, Meaning(meaning), source)
        }
    }

    val credits: String by lazy { assets.open(CREDITS_PATH).bufferedReader().use { it.readText() } }

    /** The last two columns are always the meaning in English and in Urdu. */
    private fun translated(row: List<String>) = Meaning(english = row[row.size - 2], urdu = row.last())

    private fun rows(path: String, fieldCount: Int): List<List<String>> = assets.open(
        path,
    ).bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() && !it.startsWith(COMMENT_PREFIX) }
            .map { it.split(FIELD_SEPARATOR) }
            .filter { it.size == fieldCount }
            .toList()
    }

    private companion object {
        const val VERSES_PATH = "reflections.tsv"
        const val REMEMBRANCES_PATH = "remembrances.tsv"
        const val ADHKAR_PATH = "adhkar.tsv"
        const val CREDITS_PATH = "credits.txt"
        const val ADHKAR_FIELDS = 6
        const val ALIFS = "أإآٱ"
        const val MORNING = "morning"
        const val EVENING = "evening"
        const val COMMENT_PREFIX = "#"
        const val FIELD_SEPARATOR = '\t'
        const val TRANSLATED_FIELDS = 4
        const val LAST_FIELDS = 3
    }
}
