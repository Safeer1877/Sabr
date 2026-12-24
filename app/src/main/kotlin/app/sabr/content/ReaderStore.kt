package app.sabr.content

import android.content.Context
import androidx.core.content.edit
import app.sabr.recitation.Reciter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the user likes to read. A matter of taste only, so nothing here is secret or protected. */
data class ReaderLook(
    /** One of [SIZES]. */
    val size: Int = 1,
    /** The translation under every ayah, [NONE], or null for the one that suits the language of the app. */
    val translation: String? = null,
    val reciter: Reciter = Reciter.HUSARY,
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
        }
    }

    private fun load() = ReaderLook(
        size = prefs.getInt(KEY_SIZE, 1),
        translation = prefs.getString(KEY_TRANSLATION, null),
        reciter = Reciter.entries.firstOrNull { it.name == prefs.getString(KEY_RECITER, null) } ?: Reciter.HUSARY,
    )

    private companion object {
        const val FILE = "sabr_reader"
        const val KEY_SIZE = "size"
        const val KEY_TRANSLATION = "translation"
        const val KEY_RECITER = "reciter"
    }
}
