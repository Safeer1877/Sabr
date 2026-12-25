package app.sabr.core.hadith

/**
 * What is said in a hadith, between its quotation marks, so that a card can let it stand out from the names
 * of those who passed it on. Empty when the text marks nothing.
 */
fun spokenParts(text: String): List<IntRange> {
    val parts = mutableListOf<IntRange>()
    var start = -1
    text.forEachIndexed { index, letter ->
        val isOpening = letter in OPENING || (letter == EITHER && start < 0)
        val isClosing = letter in CLOSING || letter == EITHER
        when {
            start < 0 && isOpening -> start = index
            start >= 0 && isClosing -> {
                if (index - start >= SHORTEST) parts += start..index
                start = -1
            }
        }
    }
    return parts
}

/** Parts of [text] of at most about [most] letters each, which end only where a sentence ends. */
fun inParts(text: String, most: Int): List<String> {
    val parts = mutableListOf<String>()
    var rest = text.trim()
    while (rest.length > most) {
        val ends = rest.indices.filter { rest[it] in SENTENCE_ENDS || rest[it] == '\n' }.map { rest.behind(it) }
            .filter { it < rest.length }
        val end = ends.lastOrNull { it <= most } ?: ends.firstOrNull() ?: break
        parts += rest.take(end).trim()
        rest = rest.drop(end).trim()
    }
    return if (rest.isEmpty()) parts else parts + rest
}

/** The place after a mark and after the quotation marks and brackets that close with it. */
private fun String.behind(mark: Int): Int {
    var after = mark + 1
    while (after < length && this[after].closes()) after++
    return after
}

private fun Char.closes(): Boolean = !isLetterOrDigit() && !isWhitespace() && this !in OPENING

private const val OPENING = "“«"
private const val CLOSING = "”»"
private const val EITHER = '"'
private const val SENTENCE_ENDS = ".!?؟۔"
private const val SHORTEST = 8
