package app.sabr.core.quran

/** What an ayah means in another language, with the translator's notes, exactly as they were published. */
data class Rendering(val text: String, val notes: String)

/** One translation in the list of the publisher, QuranEnc. */
data class TranslationInfo(val key: String, val language: String, val isRightToLeft: Boolean, val title: String) {

    companion object {
        private const val FIELDS = 4

        fun list(text: String): List<TranslationInfo> = text.lineSequence()
            .filter { !it.startsWith("#") }.map { it.split('\t') }.filter { it.size == FIELDS }
            .map { TranslationInfo(it[0], it[1], isRightToLeft = it[2] == "rtl", title = it.last()) }
            .toList()
    }
}

/** A whole translation, in the order of the ayahs. */
class Translation private constructor(private val renderings: List<Rendering>) {

    operator fun get(ayah: Int): Rendering = renderings[ayah - 1]

    val texts: List<String> get() = renderings.map { it.text }

    companion object {
        private const val COLUMNS = 5
        private const val TEXT = 3
        private const val NOTES = 4

        /** Reads the file that QuranEnc publishes. Null when it is not whole, so that no ayah is ever missing. */
        fun read(csv: String): Translation? {
            val rows = Csv.rows(csv).filter { it.size >= COLUMNS && it[0].toIntOrNull() != null }.toList()
            val isWhole = rows.size == Quran.AYAHS && rows.withIndex().all { (index, row) ->
                row[0].toInt() == index + 1 && row[TEXT].isNotBlank()
            }
            return if (isWhole) Translation(rows.map { Rendering(it[TEXT].trim(), it[NOTES].trim()) }) else null
        }
    }
}

/** Tables with commas, where a field in quotes may hold commas, line breaks and doubled quotes. */
internal object Csv {

    fun rows(text: String): Sequence<List<String>> = sequence {
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var isQuoted = false
        var at = 0
        while (at < text.length) {
            val character = text[at]
            when {
                isQuoted && character == '"' && text.getOrNull(at + 1) == '"' -> {
                    field.append('"')
                    at++
                }
                character == '"' -> isQuoted = !isQuoted
                isQuoted -> field.append(character)
                character == ',' -> {
                    row += field.toString()
                    field.clear()
                }
                character == '\n' -> {
                    row += field.toString()
                    field.clear()
                    yield(row)
                    row = mutableListOf()
                }
                character != '\r' -> field.append(character)
            }
            at++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) yield(row + field.toString())
    }
}
