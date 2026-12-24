package app.sabr.core.hadith

import app.sabr.core.search.SearchIndex
import app.sabr.core.search.Topics

/** One hadith as HadeethEnc publishes it. [id] is its number there. */
data class Hadith(
    val id: Int,
    val categories: List<Int>,
    val title: String,
    val text: String,
    /** The books it stands in. */
    val source: String,
    /** What the scholars say of its chain, such as authentic. */
    val grade: String,
)

/** What a hadith explains and teaches, in the words of the publisher. */
data class HadithLesson(val explanation: String, val points: List<String>)

/** The hadiths in one language. Only authentic and good ones are in the file. */
class Hadiths(text: String, private val topics: Topics) {

    val all: List<Hadith> = rows(text).map { fields ->
        Hadith(
            id = fields[0].toInt(),
            categories = fields[1].split(',').map(String::toInt),
            title = fields[2].unfold(),
            text = fields[3].unfold(),
            source = fields[4].unfold(),
            grade = fields[5].unfold(),
        )
    }.toList()

    private val byId = all.associateBy { it.id }

    /** The title says what a hadith is about, so its words count twice. */
    private val index by lazy { SearchIndex(all.map { "${it.title}\n${it.title}\n${it.text}" }) }

    operator fun get(id: Int): Hadith? = byId[id]

    /** Hadiths that fit [question]: the ones chosen for its topic first, then those with its words. */
    fun find(question: String): List<Hadith> {
        val chosen = topics.about(question).take(1).flatMap { it.hadiths }.mapNotNull(byId::get)
        return (chosen + index.find(topics.wishes(question)).map(all::get)).distinctBy { it.id }.take(MOST)
    }

    companion object {
        private const val MOST = 60

        /** The lesson of one hadith from the second, larger file, which is only read when one is opened. */
        fun lesson(lines: Sequence<String>, id: Int): HadithLesson? =
            lines.firstOrNull { it.startsWith("$id\t") }?.split('\t')?.let { (_, explanation, points) ->
                HadithLesson(explanation.unfold(), points.split("\\n").map(String::trim).filter(String::isNotEmpty))
            }

        private fun rows(text: String) =
            text.lineSequence().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split('\t') }

        private fun String.unfold() = replace("\\n", "\n")
    }
}
