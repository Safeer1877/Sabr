package app.sabr.content

import android.content.Context
import androidx.core.content.edit
import app.sabr.core.quran.ReadingPace
import app.sabr.recitation.Reciter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the user likes to read. A matter of taste only, so nothing here is secret or protected. */
/** What goes with the reader from word to word. */
enum class Guide {
    /** The light follows the thumb on the bar below the page. */
    FINGER,

    /** The light goes on by itself, as fast as the reader likes. */
    ITSELF,
    NONE,
}

data class ReaderLook(
    /** One of [SIZES]. */
    val size: Int = 1,
    /** The translation under every ayah, [NONE], or null for the one that suits the language of the app. */
    val translation: String? = null,
    val reciter: Reciter = Reciter.HUSARY,
    val guide: Guide = Guide.FINGER,
    val pace: ReadingPace = ReadingPace.MIDDLE,
    /** Pages that are turned like those of a book, instead of one long page. */
    val turnsPages: Boolean = false,
    /** The reader has once led the light with their thumb, so nobody needs to tell them. */
    val knowsLight: Boolean = false,
) {
    val sizeSp: Int get() = SIZES[size.coerceIn(SIZES.indices)]

    companion object {
        const val NONE = "none"

        /** The sizes of the Arabic, from fine to very large. */
        val SIZES = listOf(23, 27, 32, 38, 46)
    }
}

class ReaderStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val mutableLook = MutableStateFlow(load())
    val look: StateFlow<ReaderLook> = mutableLook.asStateFlow()

    fun save(look: ReaderLook) {
        mutableLook.value = look
        prefs.edit {
            putInt(KEY_SIZE, look.size)
            putString(KEY_TRANSLATION, look.translation)
            putString(KEY_RECITER, look.reciter.name)
            putString(KEY_GUIDE, look.guide.name)
            putString(KEY_PACE, look.pace.name)
            putBoolean(KEY_TURNS, look.turnsPages)
            putBoolean(KEY_KNOWS, look.knowsLight)
        }
    }

    private fun load() = ReaderLook(
        size = prefs.getInt(KEY_SIZE, 1),
        translation = prefs.getString(KEY_TRANSLATION, null),
        reciter = Reciter.entries.firstOrNull { it.name == prefs.getString(KEY_RECITER, null) } ?: Reciter.HUSARY,
        guide = Guide.entries.firstOrNull { it.name == prefs.getString(KEY_GUIDE, null) } ?: Guide.FINGER,
        pace = ReadingPace.entries.firstOrNull { it.name == prefs.getString(KEY_PACE, null) } ?: ReadingPace.MIDDLE,
        turnsPages = prefs.getBoolean(KEY_TURNS, false),
        knowsLight = prefs.getBoolean(KEY_KNOWS, false),
    )

    private companion object {
        const val FILE = "sabr_reader"
        const val KEY_SIZE = "size"
        const val KEY_TRANSLATION = "translation"
        const val KEY_RECITER = "reciter"
        const val KEY_GUIDE = "guide"
        const val KEY_PACE = "pace"
        const val KEY_TURNS = "turns_pages"
        const val KEY_KNOWS = "knows_thumb"
    }
}
