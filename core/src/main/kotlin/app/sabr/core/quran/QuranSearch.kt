package app.sabr.core.quran

import app.sabr.core.search.SearchIndex
import app.sabr.core.search.Topics

/** Finds a sura by its name, however it is spelled, and an ayah by its place, its words or its meaning. */
class QuranSearch(private val quran: Quran, plainText: String, meanings: List<String>?, private val topics: Topics) {

    private val arabic = SearchIndex(
        plainText.lineSequence().filter { it.isNotEmpty() && it[0].isDigit() }
            .map { it.substringAfter('|').substringAfter('|') }.toList(),
    )
    private val meaning = meanings?.let(::SearchIndex)

    /** Ayahs that fit [question]: the ones chosen for its topic first, then those with its words. */
    fun ayahs(question: String): List<Int> {
        quran.ayah(question)?.let { return listOf(it) }
        val chosen = topics.about(question).take(1).flatMap { it.ayahs }.mapNotNull(quran::ayah)
        val wishes = topics.wishes(question)
        val isArabic = question.any { it in '\u0600'..'\u06FF' }
        val found = (if (isArabic) arabic.find(wishes) else emptyList()) + meaning?.find(wishes).orEmpty()
        return (chosen + found.map { it + 1 }).distinct().take(MOST)
    }

    private companion object {
        const val MOST = 60
    }
}

/** The suras whose name or number fits [question]. All of them when it is empty. */
fun Quran.surasNamed(question: String): List<Sura> {
    val wanted = question.trim()
    if (wanted.isEmpty()) return suras
    wanted.toIntOrNull()?.let { number -> return suras.filter { it.number == number } }
    val sound = sound(wanted)
    if (sound.length < 2) return emptyList()
    val names = suras.associateWith { listOf(sound(it.latin), sound(it.arabic)) }
    val exact = suras.filter { sura ->
        names.getValue(sura).any { it.startsWith(sound) } || sura.english.contains(wanted, ignoreCase = true)
    }
    return exact.ifEmpty {
        if (sound.length < LONG_ENOUGH) {
            emptyList()
        } else {
            suras.filter { sura ->
                names.getValue(
                    sura,
                ).any { isClose(it, sound) }
            }
        }
    }
}

/** How a name sounds, so that Yaseen, Yasin and Ya-Sin, or Al-Mulk and mulk, are one. */
private fun sound(name: String): String {
    val folded = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).lowercase()
        .replace(LEADING, "").filter { it.isLetter() }
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ی', 'ي').replace('ة', 'ه')
        .replace('ہ', 'ه').replace('ھ', 'ه').replace('ک', 'ك')
    return folded.replace("ee", "i").replace("oo", "u").replace("ou", "u").replace("aw", "au").replace("q", "k")
        .replace("dh", "d").replace("th", "t").replace(REPEATED) { it.groupValues[1] }
}

private val LEADING = Regex("""^((sura|surah|surat|سورة|سورہ)\s+)?((al|ar|as|at|ad|an|az|ash|adh|ath)[-\s]+|ال)?""")
private val REPEATED = Regex("""(.)\1+""")
private const val LONG_ENOUGH = 4

/** At most one letter is missing, added or different. */
private fun isClose(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    val start = a.commonPrefixWith(b).length
    val restA = a.drop(start)
    val restB = b.drop(start)
    return restA.drop(1) == restB.drop(1) || restA.drop(1) == restB || restA == restB.drop(1)
}
