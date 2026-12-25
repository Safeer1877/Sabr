package app.sabr.core.quran

data class Sura(
    val number: Int,
    val arabic: String,
    val latin: String,
    val english: String,
    val isMeccan: Boolean,
    /** The number of its first ayah in the whole Qur'an, from 1. */
    val first: Int,
    val ayahs: Int,
) {
    val last: Int get() = first + ayahs - 1
}

/**
 * The Qur'an as Tanzil publishes it, with its suras, its thirty parts and the 604 pages of the Madinah
 * mushaf. Every ayah has one number from 1 to 6236. The text is never changed, not even by a sign.
 */
class Quran(text: String, divisions: String) {

    private val wordCounts = IntArray(AYAHS + 1)

    private val verses: List<String> = text.lineSequence()
        .filter { it.isNotEmpty() && it[0].isDigit() }
        .map { it.substringAfter('|').substringAfter('|') }
        .toList()

    val suras: List<Sura>

    /** The first ayah of every page, and of every one of the thirty parts. */
    private val pageStarts: IntArray
    private val juzStarts: IntArray
    private val prostrations: Set<Int>

    init {
        val rows = divisions.lines().map { it.split('\t') }
        var first = 1
        suras = rows.filter { it[0] == "S" }.mapIndexed { index, row ->
            val (arabic, latin, english) = row.drop(2)
            val count = row[1].toInt()
            Sura(index + 1, arabic, latin, english, row.last() == "Meccan", first, count).also { first += it.ayahs }
        }
        fun starts(kind: String) =
            rows.filter { it[0] == kind }.map { number(it[1].toInt(), it[2].toInt()) }.toIntArray()
        pageStarts = starts("P")
        juzStarts = starts("J")
        prostrations = starts("D").toSet()
        require(verses.size == AYAHS && first == AYAHS + 1 && pageStarts.size == PAGES && juzStarts.size == PARTS)
    }

    /** The number of an ayah in the whole Qur'an. */
    fun number(sura: Int, ayah: Int): Int = suras[sura - 1].first + ayah - 1

    fun sura(ayah: Int): Sura = suras[suras.binarySearchBy(ayah) { it.first }.let { if (it < 0) -it - 2 else it }]

    /** The place of an ayah inside its sura, from 1. */
    fun inSura(ayah: Int): Int = ayah - sura(ayah).first + 1

    /** How an ayah is written in a reference, such as 2:255. */
    fun reference(ayah: Int): String = "${sura(ayah).number}:${inSura(ayah)}"

    /** The ayah of a reference such as 2:255, or null when there is none. */
    fun ayah(reference: String): Int? {
        val (sura, ayah) = REFERENCE.matchEntire(reference.trim())?.destructured ?: return null
        val inside = suras.getOrNull(sura.toInt() - 1) ?: return null
        return ayah.toInt().takeIf { it in 1..inside.ayahs }?.let { inside.first + it - 1 }
    }

    fun page(ayah: Int): Int = pageStarts.countUpTo(ayah)

    fun juz(ayah: Int): Int = juzStarts.countUpTo(ayah)

    fun ayahsOfPage(page: Int): IntRange = pageStarts[page - 1]..<(pageStarts.getOrNull(page) ?: (AYAHS + 1))

    /** The pages of one of the thirty parts. */
    fun pagesOfJuz(juz: Int): IntRange {
        val first = page(juzStarts[juz - 1])
        return first..<(juzStarts.getOrNull(juz)?.let(::page) ?: (PAGES + 1))
    }

    fun isProstration(ayah: Int): Boolean = ayah in prostrations

    /** The words "In the name of Allah" that Tanzil writes before the first ayah of a sura, or null. */
    fun opening(ayah: Int): String? {
        val sura = sura(ayah)
        if (ayah != sura.first || sura.number == 1 || sura.number == WITHOUT_OPENING) return null
        return verses[ayah - 1].split(' ').take(OPENING_WORDS).joinToString(" ")
    }

    /** The words of an ayah, without the opening that stands before it. */
    fun words(ayah: Int): String {
        val whole = verses[ayah - 1]
        return opening(ayah)?.let { whole.drop(it.length + 1) } ?: whole
    }

    /** How many words an ayah has. Signs are not words. */
    fun wordsIn(ayah: Int): Int {
        if (wordCounts[ayah] == 0) wordCounts[ayah] = wordEnds(words(ayah)).size
        return wordCounts[ayah]
    }

    /**
     * How an ayah begins, for a list. A long one ends only where the signs of the text allow a pause, so
     * that no word is cut and no meaning is broken off. If there is no such place the whole ayah is shown.
     */
    fun beginning(ayah: Int): String {
        val parts = words(ayah).split(' ')
        if (parts.size <= SHORT) return parts.joinToString(" ")
        val pauses = parts.indices.filter { index -> parts[index].any(PAUSES::contains) }
        val end = pauses.lastOrNull { it < SHORT } ?: pauses.firstOrNull()
        if (end == null || end == parts.lastIndex) return parts.joinToString(" ")
        return parts.take(end + 1).joinToString(" ") + " …"
    }

    private fun IntArray.countUpTo(ayah: Int): Int = binarySearch(ayah).let { if (it < 0) -it - 1 else it + 1 }

    companion object {
        /** An ayah of so many words and signs is always shown in full. */
        private const val SHORT = 14

        /** The signs that allow the reader to pause: must, may as well not, may, and may as well. */
        private const val PAUSES = "\u06D8\u06D6\u06DA\u06D7"

        const val AYAHS = 6236
        const val PAGES = 604
        const val PARTS = 30
        private const val WITHOUT_OPENING = 9
        private const val OPENING_WORDS = 4
        private val REFERENCE = Regex("""(\d{1,3})\s*[:.\s/-]\s*(\d{1,3})""")
    }
}
