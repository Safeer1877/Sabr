package app.sabr.system

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.view.ContextThemeWrapper
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import app.sabr.SabrApplication
import java.util.Locale

/** The languages Sabr speaks. Each has its own name, so whoever landed in the wrong one finds the way back. */
enum class Language(val tag: String, val ownName: String) {
    ENGLISH("en", "English"),
    ARABIC("ar", "العربية"),
    URDU("ur", "اردو"),
}

/**
 * The language of Sabr alone. From Android 13 on the phone itself remembers it for each app, and shows the
 * same choice in its settings. Before that Sabr remembers it, and lays it over everything it says.
 */
object Languages {
    private const val STORE = "language"
    private const val TAG = "tag"

    /** What was chosen for Sabr, or null while it follows the phone. */
    fun chosen(context: Context): Language? {
        val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.manager()?.applicationLocales?.get(0)?.language
        } else {
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString(TAG, null)
        }
        return Language.entries.find { it.tag == tag }
    }

    /** Changes it at once. The open page is built anew, and stays where it is. */
    fun choose(context: Context, language: Language?) {
        if (language == chosen(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.manager()?.applicationLocales = LocaleList.forLanguageTags(language?.tag.orEmpty())
        } else {
            context.getSharedPreferences(
                STORE,
                Context.MODE_PRIVATE,
            ).edit(commit = true) { putString(TAG, language?.tag) }
            (context.applicationContext as? SabrApplication)?.speakChosenLanguage()
        }
    }

    /** What has to be laid over the usual settings of a page or of the app. Null when the phone does it itself. */
    fun overlay(context: Context): Configuration? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return null
        val language = chosen(context) ?: return null
        return Configuration().apply { setLocales(LocaleList(Locale.forLanguageTag(language.tag))) }
    }

    /** The languages of the phone itself, whatever Sabr speaks. */
    fun ofPhone(context: Context): LocaleList =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.manager()?.systemLocales ?: LocaleList.getDefault()
        } else {
            Resources.getSystem().configuration.locales
        }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun Context.manager(): LocaleManager? = getSystemService(LocaleManager::class.java)
}

/** For the pages: called before anything of them is read. */
fun ContextThemeWrapper.speakChosenLanguage(base: Context) {
    Languages.overlay(base)?.let(::applyOverrideConfiguration)
}

/** The same place, with its texts in other languages. */
fun Context.speaking(languages: LocaleList): Context =
    createConfigurationContext(Configuration().apply { setLocales(languages) })
