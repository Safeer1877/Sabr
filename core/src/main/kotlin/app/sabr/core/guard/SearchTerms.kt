package app.sabr.core.guard

import java.text.Normalizer
import java.util.Locale

/**
 * Recognises a search for explicit content.
 *
 * Someone who searches "how to stop watching porn" or "is porn haram" is asking for help, and
 * must never be turned away. A search with any word of help or learning in it is always allowed.
 */
class SearchTerms private constructor(private val explicit: Set<String>, private val helpful: Set<String>) {

    fun isExplicitSearch(text: String): Boolean {
        val words = words(text)
        return words.any { it in explicit } && words.none { it in helpful }
    }

    companion object {
        /** One word per line; words after a `[help]` line are the words that always allow a search. */
        fun parse(text: String): SearchTerms {
            val lines = text.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toList()
            val split = lines.indexOf(HELP_SECTION).takeIf { it >= 0 } ?: lines.size
            return SearchTerms(
                explicit = lines.take(split).flatMapTo(HashSet(), ::words),
                helpful = lines.drop(split + 1).flatMapTo(HashSet(), ::words),
            )
        }

        private fun words(text: String): List<String> = Normalizer.normalize(text, Normalizer.Form.NFKD)
            .replace(marks, "")
            .lowercase(Locale.ROOT)
            .split(separators)
            .filter { it.isNotEmpty() }

        private const val HELP_SECTION = "[help]"
        private val marks = Regex("\\p{M}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")
    }
}
