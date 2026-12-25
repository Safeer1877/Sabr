package app.sabr.content

import android.content.Context
import app.sabr.core.feed.HadithFeed
import app.sabr.core.feed.Subjects
import app.sabr.core.hadith.HadithLesson
import app.sabr.core.hadith.Hadiths
import app.sabr.core.quran.Quran
import app.sabr.core.quran.QuranSearch
import app.sabr.core.quran.Translation
import app.sabr.core.quran.TranslationInfo
import app.sabr.core.search.Topics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The Qur'an, its translations and the hadiths. All of it is in the app and works without internet;
 * further translations are fetched from their publisher when the user asks for one. Each book is read
 * once, away from the screen, the first time it is opened.
 */
class BookLibrary(private val context: Context, private val scope: CoroutineScope) {

    private val folder = File(context.filesDir, "translations")
    private val once = Mutex()
    private val opened = mutableMapOf<String, Any>()

    private val quran: Deferred<Quran> = later { Quran(asset("quran/uthmani.txt"), asset("quran/divisions.tsv")) }
    private val topics: Deferred<Topics> = later { Topics.read(asset("hadith/topics.tsv")) }

    /** Everything QuranEnc publishes, in the order of its list. */
    val translations: List<TranslationInfo> by lazy { TranslationInfo.list(asset("quran/translations.tsv")) }

    /** What puts the feed together, in one language. */
    suspend fun feed(language: String): HadithFeed {
        val hadiths = hadiths(language)
        val topics = topics()
        return checkNotNull(
            open("f-$language") { HadithFeed(hadiths, topics, Subjects(asset("hadith/subjects.tsv"), topics)) },
        )
    }

    suspend fun quran(): Quran = quran.await()

    suspend fun topics(): Topics = topics.await()

    /** Whether a translation can be read without internet. */
    fun isHere(key: String): Boolean = key in BUNDLED || file(key).exists()

    fun canRemove(key: String): Boolean = key !in BUNDLED && file(key).exists()

    /** The translation with [key], or null when it is not on the phone or its file is damaged. */
    suspend fun translation(key: String): Translation? = open("t-$key") {
        val text = if (key in BUNDLED) asset("quran/$key.csv") else file(key).takeIf(File::exists)?.readText()
        text?.let(Translation::read)
    }

    suspend fun hadiths(language: String): Hadiths {
        val topics = topics()
        return checkNotNull(open("h-$language") { Hadiths(asset("hadith/${known(language)}.tsv"), topics) })
    }

    suspend fun lesson(language: String, id: Int): HadithLesson? = withContext(Dispatchers.Default) {
        context.assets.open(
            "hadith/${known(language)}-more.tsv",
        ).bufferedReader().use { Hadiths.lesson(it.lineSequence(), id) }
    }

    suspend fun search(translation: String?): QuranSearch {
        val quran = quran()
        val topics = topics()
        val meanings = translation?.let { translation(it) }?.texts
        // The index of a whole translation is large, so only the one in use is kept.
        once.withLock { opened.keys.removeAll { it.startsWith("s-") && it != "s-$translation" } }
        return checkNotNull(open("s-$translation") { QuranSearch(quran, asset("quran/clean.txt"), meanings, topics) })
    }

    /** Fetches the newest version of a translation from its publisher. Throws [IOException] when that fails. */
    suspend fun fetch(key: String, onPart: (Int) -> Unit) {
        val list = File(context.cacheDir, "translations.json")
        Web.save("https://quranenc.com/api/v1/translations/list", list, MOST_BYTES)
        val address = withContext(Dispatchers.Default) { address(list.readText(), key) }
        val next = File(folder, "$key.new")
        Web.save(address, next, MOST_BYTES, onPart)
        withContext(Dispatchers.Default) {
            val isWhole = Translation.read(next.readText()) != null
            if (!isWhole || !next.renameTo(file(key))) {
                next.delete()
                throw IOException("The translation was not whole")
            }
        }
        forget(key)
    }

    suspend fun remove(key: String) {
        withContext(Dispatchers.IO) { file(key).delete() }
        forget(key)
    }

    private suspend fun forget(key: String) = once.withLock { opened.keys.removeAll(setOf("t-$key", "s-$key")) }

    private fun address(list: String, key: String): String {
        val all = runCatching { JSONObject(list).getJSONArray("translations") }.getOrNull() ?: throw IOException("No list")
        return (0 until all.length()).map(all::getJSONObject).firstOrNull { it.optString("key") == key }
            ?.optString("csv_url")?.takeIf { it.startsWith("https://") } ?: throw IOException("$key is not offered")
    }

    private fun file(key: String) = File(folder, "$key.csv")

    private fun known(language: String) = if (language in LANGUAGES) language else LANGUAGES.first()

    @Suppress("UNCHECKED_CAST") // Every key begins with the kind of book it stands for.
    private suspend fun <T : Any> open(key: String, read: () -> T?): T? = withContext(Dispatchers.Default) {
        once.withLock { (opened[key] as T?) ?: read()?.also { opened[key] = it } }
    }

    private fun <T> later(read: () -> T) = scope.async(Dispatchers.Default, CoroutineStart.LAZY) { read() }

    private fun asset(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }

    companion object {
        /** The explanation in Arabic, which has the same form as a translation. */
        const val EXPLANATION = "arabic_moyassar"
        val BUNDLED = setOf("english_saheeh", "urdu_junagarhi", EXPLANATION)
        private val LANGUAGES = listOf("en", "ar", "ur")
        private const val MOST_BYTES = 40L * 1024 * 1024

        /** What someone who uses Sabr in [language] reads under the Arabic, until they choose. */
        fun usual(language: String): String? = when (language) {
            "ar" -> null
            "ur" -> "urdu_junagarhi"
            else -> "english_saheeh"
        }
    }
}
