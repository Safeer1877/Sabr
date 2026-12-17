package app.sabr.content

import android.content.res.AssetManager

data class Verse(val reference: String, val arabic: String, val meaning: String)

data class Remembrance(val arabic: String, val transliteration: String, val meaning: String)

class ReflectionLibrary(private val assets: AssetManager) {

    val verses: List<Verse> by lazy {
        rows(VERSES_PATH).map { (reference, arabic, meaning) -> Verse(reference, arabic, meaning) }
    }

    val remembrances: List<Remembrance> by lazy {
        rows(
            REMEMBRANCES_PATH,
        ).map { (arabic, transliteration, meaning) -> Remembrance(arabic, transliteration, meaning) }
    }

    private fun rows(path: String): List<List<String>> = assets.open(path).bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() && !it.startsWith(COMMENT_PREFIX) }
            .map { it.split(FIELD_SEPARATOR) }
            .filter { it.size == FIELD_COUNT }
            .toList()
    }

    private companion object {
        const val VERSES_PATH = "reflections.tsv"
        const val REMEMBRANCES_PATH = "remembrances.tsv"
        const val COMMENT_PREFIX = "#"
        const val FIELD_SEPARATOR = '\t'
        const val FIELD_COUNT = 3
    }
}
