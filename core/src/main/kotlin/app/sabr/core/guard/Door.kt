package app.sabr.core.guard

/**
 * Knows the pages of Android on which Sabr could be switched off or removed within seconds: Guard's own
 * switch, the page about the app, the question whether to remove it, and the one that cuts the filter.
 *
 * A page counts only if it is about Sabr and also offers that. Everything else in the settings stays
 * open, and so does installing a newer Sabr.
 */
class Door(names: Set<String>, descriptions: Set<String>, words: Set<String>) {

    private val names = names.mapTo(HashSet(), ::plain)
    private val words = words.mapTo(HashSet(), ::plain) - ""

    /** Android shows the whole description only beside Guard's switch. */
    private val descriptions = descriptions.map { plain(it).take(DESCRIPTION_LENGTH) }
        .filter { it.length == DESCRIPTION_LENGTH }

    fun isAt(texts: Collection<String>): Boolean {
        val page = texts.mapTo(HashSet(), ::plain)
        val isSwitch = page.any { text -> descriptions.any { it in text } }
        return isSwitch || page.any { it in names } && page.any { it in words }
    }

    companion object {
        private const val DESCRIPTION_LENGTH = 40
        private val gaps = Regex("\\s+")

        private fun plain(text: String): String = text.replace(gaps, " ").trim().lowercase()

        /** One word or sentence in each line. `#` starts a comment. */
        fun parseWords(text: String): Set<String> =
            text.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toSet()
    }
}
