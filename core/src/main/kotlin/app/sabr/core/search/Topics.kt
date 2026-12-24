package app.sabr.core.search

/**
 * Something people look for help with. [words] are what they may type for it in any language, and
 * [ayahs] and [hadiths] were chosen by hand for it, as sura:ayah and as the number at the source.
 */
data class Topic(val key: String, val words: List<String>, val ayahs: List<String>, val hadiths: List<Int>)

/** Turns a question in everyday words into what to look for. */
class Topics(val all: List<Topic>) {

    private val byWord: Map<String, List<Topic>> = all
        .flatMap { topic -> topic.words.flatMap(Words::of).distinct().map { it to topic } }
        .groupBy({ it.first }, { it.second })

    /** The topics that a question is about, the likeliest first. */
    fun about(question: String): List<Topic> = Words.ofQuestion(question).flatMap { byWord[it].orEmpty() }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    /** The words of a question, each with those of its topic, which count for less. */
    fun wishes(question: String): List<Wish> = Words.ofQuestion(question).distinct().map { word ->
        val alike = byWord[word].orEmpty().flatMap { it.words }.flatMap(Words::of).distinct()
        Wish(alike.associateWith { ALIKE } + (word to 1.0))
    }

    companion object {
        private const val ALIKE = 0.4
        private const val FIELDS = 4

        /** One topic in each line: key, words, ayahs, hadiths, with commas inside a field. */
        fun read(text: String): Topics = Topics(
            text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
                val fields = line.split('\t')
                require(fields.size == FIELDS) { line }
                val (words, ayahs, hadiths) = fields.drop(1).map { it.items() }
                Topic(fields[0], words, ayahs, hadiths.map(String::toInt))
            }.toList(),
        )

        private fun String.items() = split(',').map(String::trim).filter(String::isNotEmpty)
    }
}
