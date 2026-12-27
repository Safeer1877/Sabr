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

/**
 * Parts of an ayah of at most about [most] letters each, for a picture that cannot hold it whole. An ayah is only
 * ever parted at a sign that allows the reader to pause, never at one that forbids it, and no word is left out.
 */
fun ayahInParts(ayah: String, most: Int): List<String> {
    val pauses = ayah.indices.filter { ayah[it] in MAY_PAUSE }
    val parts = mutableListOf<String>()
    var from = 0
    while (ayah.length - from > most) {
        val ahead = pauses.map { it + 1 }.filter { it > from && it < ayah.length }
        val end = ahead.lastOrNull { it - from <= most } ?: ahead.firstOrNull() ?: break
        parts += ayah.substring(from, end).trim()
        from = end
    }
    return parts + ayah.substring(from).trim()
}

/** The signs that ask for a pause or allow one. Two others beside them forbid it, or allow it only once of twice. */
private const val MAY_PAUSE = "\u06D6\u06D7\u06D8\u06DA"
