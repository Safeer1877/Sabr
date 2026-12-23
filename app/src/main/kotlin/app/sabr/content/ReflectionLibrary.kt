package app.sabr.content

import android.content.res.AssetManager

data class Verse(val reference: String, val arabic: String, val meaning: String)

data class Remembrance(val arabic: String, val transliteration: String, val meaning: String)

/** One morning or evening remembrance, said [times] times. */
data class Dhikr(
    val isForMorning: Boolean,
    val isForEvening: Boolean,
    val times: Int,
    val arabic: String,
    val transliteration: String,
    val meaning: String,
    val source: String,
)

class ReflectionLibrary(private val assets: AssetManager) {

    val verses: List<Verse> by lazy {
        rows(VERSES_PATH).map { (reference, arabic, meaning) -> Verse(reference, arabic, meaning) }
    }

    val remembrances: List<Remembrance> by lazy {
        rows(
            REMEMBRANCES_PATH,
        ).map { (arabic, transliteration, meaning) -> Remembrance(arabic, transliteration, meaning) }
    }

    val adhkar: List<Dhikr> by lazy {
        rows(ADHKAR_PATH, ADHKAR_FIELDS).map { fields ->
            val (time, times, arabic) = fields
            val (transliteration, meaning, source) = fields.takeLast(FIELD_COUNT)
            Dhikr(time != EVENING, time != MORNING, times.toInt(), arabic, transliteration, meaning, source)
        }
    }

    private fun rows(path: String, fieldCount: Int = FIELD_COUNT): List<List<String>> = assets.open(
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
        const val ADHKAR_FIELDS = 6
        const val MORNING = "morning"
        const val EVENING = "evening"
        const val COMMENT_PREFIX = "#"
        const val FIELD_SEPARATOR = '\t'
        const val FIELD_COUNT = 3
    }
}
