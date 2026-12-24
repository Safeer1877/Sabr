package app.sabr.core.quran

private const val SENTENCE_ENDS = ".!?؟۔"

/** For the last few words, a third of the usual length, it is not worth leaving anything out. */
private const val FEW = 3

/**
 * How a hadith or a meaning begins, for a list: the sentences that fit into about [most] letters. It never
 * stops within a sentence, not even at a comma, because "there is no god" with the rest left out would say
 * the opposite. A sentence that is longer is shown to its end.
 */
fun String.beginning(most: Int): String {
    if (length <= most + most / FEW) return this
    val ends = indices.filter { this[it] in SENTENCE_ENDS }.mapNotNull(::endBehind)
    val end = ends.lastOrNull { it <= most } ?: ends.firstOrNull() ?: length
    return if (end == length) this else take(end) + " …"
}

/** Right before the space that follows a [mark], behind any quotation mark or note. Null if there is no space. */
private fun String.endBehind(mark: Int): Int? {
    var after = mark + 1
    while (after < length && !this[after].isLetter() && !this[after].isWhitespace()) after++
    return after.takeIf { it == length || this[it].isWhitespace() }
}
