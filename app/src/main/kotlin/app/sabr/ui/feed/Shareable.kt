package app.sabr.ui.feed

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import app.sabr.R
import app.sabr.content.BookLibrary
import app.sabr.core.hadith.Hadith
import app.sabr.ui.reading.sourceIn
import app.sabr.ui.reading.withoutNotes
import kotlin.random.Random

/** The drawing behind the words: what it shows, and how chance has laid it out. */
data class PictureLook(val kind: SceneKind, val seed: Int) {
    /** Another drawing, never of the same kind. */
    fun other(chance: Random = Random.Default) =
        PictureLook((SceneKind.entries - kind).random(chance), chance.nextInt())

    companion object {
        fun any(chance: Random = Random.Default) = PictureLook(SceneKind.entries.random(chance), chance.nextInt())
    }
}

/** Something that can be sent to others, as a picture or as text. */
sealed interface Shareable {
    /** The drawing the picture begins with. */
    val look: PictureLook
    val text: String
    val onShared: () -> Unit

    /** An ayah: always its own words, and their meaning below them when there is a translation. */
    class OfAyah(val arabic: String, meaning: String?, val place: String, credit: String?) : Shareable {
        val meaning = meaning?.withoutNotes()

        /** Whose translation it is belongs beside every translation. */
        val credit = credit.takeIf { meaning != null }.orEmpty()
        override val look = PictureLook.any()
        override val text = listOf(arabic, meaning, place, credit.takeIf { meaning != null }).filterNotNull()
            .joinToString("\n\n")
        override val onShared = {}
    }

    class OfHadith(
        val hadith: Hadith,
        val source: String,
        val credit: String,
        /** Fetches the words as they were said. Null for whoever reads them already. */
        val original: (suspend () -> String?)?,
        val sign: String? = null,
        override val look: PictureLook = PictureLook.any(),
        override val onShared: () -> Unit = {},
    ) : Shareable {
        override val text = "${hadith.text}\n\n${hadith.source}\n${hadith.grade}\n\n$credit"
    }

    /** The days with Sabr: only the number, and nothing of what was done in them. */
    class OfDays(val days: Int, val words: String) : Shareable {
        override val look = PictureLook.any()
        override val text = "$days $words"
        override val onShared = {}
    }
}

/** A hadith with its source and its number, in the language it is read in. */
fun Context.shareable(
    hadith: Hadith,
    books: BookLibrary,
    sign: String? = null,
    look: PictureLook = PictureLook.any(),
    onShared: () -> Unit = {},
): Shareable {
    val isArabic = getString(R.string.content_language) == "ar"
    return Shareable.OfHadith(
        hadith,
        hadith.sourceIn(this),
        getString(R.string.hadith_credit, hadith.id),
        original = if (isArabic) null else suspend { books.hadiths("ar")[hadith.id]?.text },
        sign,
        look,
        onShared,
    )
}

/** Holds what is being shared, above all pages, so that every page shares in the same way. */
class ShareBox : ViewModel() {
    var shown by mutableStateOf<Shareable?>(null)
        private set

    fun open(what: Shareable) {
        shown = what
    }

    fun close() {
        shown = null
    }
}

val LocalShare = staticCompositionLocalOf { ShareBox() }
