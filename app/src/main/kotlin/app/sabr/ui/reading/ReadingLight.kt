package app.sabr.ui.reading

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import app.sabr.core.quran.Quran
import app.sabr.core.quran.ReadingTrail
import app.sabr.core.quran.WordPlace
import app.sabr.core.quran.wordEnds

/** How far the light went with one step, so that the finger can feel the difference. */
enum class Step { NONE, WORD, AYAH, PAGE }

/**
 * The light that goes with the reader from word to word. Where it is, is the bookmark; what it went over,
 * was read. It knows nothing of the screen.
 */
@Stable
class ReadingLight(val quran: Quran, start: WordPlace, isResumed: Boolean, private val onRead: (Int) -> Unit) {

    private val trail = ReadingTrail(quran)
    private val shares = mutableStateMapOf<Int, Float>()
    private val watched = HashMap<Int, Long>()

    /** The words between [begin] and [place] stand in full light. */
    var begin by mutableStateOf(WordPlace(if (isResumed) firstOnPage(start) else start.ayah))
        private set
    var place by mutableStateOf(start)
        private set

    /** Whether the light goes on by itself just now. */
    var isRunning by mutableStateOf(false)

    init {
        if (isResumed) trail.resume(start)
        look(quran.page(start.ayah), isNew = false)
    }

    private fun firstOnPage(at: WordPlace) = quran.ayahsOfPage(quran.page(at.ayah)).first

    /** How much of a page was read since the reader opened, from 0 to 1. */
    fun share(page: Int): Float = shares[page] ?: 0f

    fun moveTo(next: WordPlace): Step {
        val last = place
        if (next == last) return Step.NONE
        val isFar = next.ayah - last.ayah > FAR || next < begin
        trail.move(last, next)
        if (isFar) begin = WordPlace(next.ayah)
        place = next
        val isWhole = next.read == quran.wordsIn(next.ayah)
        val page = quran.page(next.ayah)
        val isRead = (quran.page(last.ayah).coerceAtMost(page)..page).count { look(it) } > 0
        return when {
            next < last -> Step.WORD
            isRead || (isWhole && next.ayah == quran.ayahsOfPage(page).last) -> Step.PAGE
            isWhole || next.ayah != last.ayah -> Step.AYAH
            else -> Step.WORD
        }
    }

    /** The word after this one, or null at the end of the Qur'an. */
    fun next(): WordPlace? = when {
        place.read < quran.wordsIn(place.ayah) -> place.copy(read = place.read + 1)
        place.ayah < Quran.AYAHS -> WordPlace(place.ayah + 1, 1)
        else -> null
    }

    /** The word before this one, or null at the very beginning. */
    fun previous(): WordPlace? = when {
        place.read > 1 -> place.copy(read = place.read - 1)
        place.ayah > 1 -> (place.ayah - 1).let { WordPlace(it, quran.wordsIn(it)) }
        else -> null
    }

    /** The recitation has said [ayah] to its end, and the reader followed it. */
    fun heard(ayah: Int) {
        trail.hear(ayah)
        look(quran.page(ayah))
        place = WordPlace(ayah, quran.wordsIn(ayah))
        if (begin.ayah > ayah || ayah - begin.ayah > FAR * FAR) begin = WordPlace(ayah)
    }

    /**
     * For those who read without the light: a page counts once its end was in view and there was time
     * enough to read it.
     */
    fun watch(page: Int, millis: Long, isEndInView: Boolean) {
        val spent = (watched[page] ?: 0) + millis
        watched[page] = spent
        val needed = quran.ayahsOfPage(page).sumOf(quran::wordsIn) * QUICK_WORD_MILLIS
        val share = spent.toFloat() / needed
        set(page, if (share >= 1f && isEndInView) 1f else share.coerceAtMost(ALMOST))
    }

    fun forget(page: Int) {
        trail.clear(page)
        watched -= page
        shares -= page
    }

    private fun look(page: Int, isNew: Boolean = true): Boolean = set(page, trail.share(page), isNew)

    private fun set(page: Int, share: Float, isNew: Boolean = true): Boolean {
        val isDone = share >= 1f && share(page) < 1f
        if (share > share(page)) shares[page] = share
        if (isDone && isNew) onRead(page)
        return isDone
    }

    private companion object {
        /** So many ayahs further on is another place, not the same reading. */
        const val FAR = 12
        const val ALMOST = 0.96f

        /** Nobody who reads the words is faster than this. */
        const val QUICK_WORD_MILLIS = 140L
    }
}

/** The ayahs of one stretch of text, and where each of their words stands in it. */
class LitText(quran: Quran, val ayahs: IntRange) {
    private val starts = IntArray(ayahs.count())
    private val ends: List<List<Int>>
    val text: AnnotatedString

    init {
        val found = mutableListOf<List<Int>>()
        text = buildAnnotatedString {
            ayahs.forEachIndexed { index, ayah ->
                starts[index] = length
                found += wordEnds(quran.words(ayah))
                appendAyah(quran, ayah)
                if (ayah != ayahs.last) append(' ')
            }
        }
        ends = found
    }

    /** The place just after the word at [offset], and whether it is the sign that closes the ayah. */
    fun at(offset: Int): Pair<WordPlace, Boolean> {
        val index = starts.indexOfLast { it <= offset }.coerceAtLeast(0)
        val word = ends[index].indexOfFirst { offset - starts[index] <= it }
        val isSign = word < 0
        return WordPlace(ayahs.first + index, if (isSign) ends[index].size else word + 1) to isSign
    }

    /** Where the last word before [place] ends. Places before and after this text lie at its edges. */
    fun end(place: WordPlace): Int = when {
        place.ayah < ayahs.first -> 0
        place.ayah > ayahs.last -> text.length
        place.read == 0 -> starts[place.ayah - ayahs.first]
        else -> starts[place.ayah - ayahs.first] + ends[place.ayah - ayahs.first][place.read - 1]
    }

    /** Where [ayah] begins, and where its sign ends. Null when it is not in this text. */
    fun whole(ayah: Int): IntRange? {
        if (ayah !in ayahs) return null
        val index = ayah - ayahs.first
        return starts[index]..(if (ayah == ayahs.last) text.length else starts[index + 1] - 1)
    }

    /** The word just before [place], or null when that is not in this text. */
    fun word(place: WordPlace): IntRange? {
        if (place.ayah !in ayahs || place.read == 0) return null
        val start = end(place.copy(read = place.read - 1))
        return (if (text[start] == ' ') start + 1 else start)..end(place)
    }
}
