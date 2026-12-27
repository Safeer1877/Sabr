package app.sabr.ui.reading

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sabr.appContainer
import app.sabr.content.ReaderLook
import app.sabr.core.feed.Card
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.core.quran.ReadingNews
import app.sabr.core.quran.WordPlace
import app.sabr.ui.Destination
import app.sabr.ui.today
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

/** The Qur'an and the hadiths: what is open, and what the user reads, hears and keeps. */
class ReadingViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    private val practices = container.practice
    val books = container.books
    val look = container.reader.look
    val player = container.recitation
    val recitations = container.recitations
    val practice = practices.value
    private val mutableQuran = MutableStateFlow<Quran?>(null)

    /** Null for the short moment until the text has been read from the app. */
    val quran: StateFlow<Quran?> = mutableQuran.asStateFlow()

    private var start = WordPlace(1)
    private var isResumed = false
    private var openLight: ReadingLight? = null

    /** What the last page that was read has brought. */
    var news by mutableStateOf<ReadingNews?>(null)

    /** Where the reader, and the lists that belong to it, go back to. */
    var returnsTo by mutableStateOf(Destination.QURAN)
        private set

    /** Where the daily moment was opened from. */
    var momentFrom by mutableStateOf(Destination.HOME)
        private set
    var momentCard by mutableIntStateOf(0)
    var momentFirst: Card? = null
        private set

    /** Which words greet on Home. Every visit has others. */
    var homeVisit by mutableIntStateOf(Random.nextInt())
        private set
    var homeCard: Card? = null

    fun greetAgain() {
        homeVisit = Random.nextInt()
    }

    var question by mutableStateOf("")

    /** Whether the list of what was kept shows ayahs or hadiths. */
    var shownKept by mutableStateOf(SavedKind.AYAH)

    init {
        viewModelScope.launch { mutableQuran.value = books.quran() }
    }

    /** Opens the reader at [at], or where the user stopped when it is null. */
    fun open(at: Int?, from: Destination) {
        start = at?.let(::WordPlace) ?: practice.value.run { WordPlace(lastAyah.coerceAtLeast(1), lastWord) }
        isResumed = at == null
        openLight = null
        news = null
        returnsTo = from
    }

    fun openSura(number: Int, from: Destination) = open(quran.value?.let { it.suras[number - 1].first }, from)

    /** The words of Home open first: whoever taps them wants to read exactly those. */
    fun openMoment(from: Destination) {
        momentFrom = from
        momentFirst = homeCard
        momentCard = 0
    }

    fun changeLook(change: ReaderLook.() -> ReaderLook) = container.reader.save(look.value.change())

    /** The light of this visit to the reader. It stays while the user chooses a voice or a translation. */
    fun light(quran: Quran): ReadingLight = openLight ?: ReadingLight(quran, start, isResumed, ::read).also {
        openLight = it
    }

    /** The place to come back to. */
    fun stopAt(at: WordPlace) = practices.update { it.copy(lastAyah = at.ayah, lastWord = at.read) }

    fun changeGoal(pages: Int) = practices.update { it.copy(pageGoal = pages) }

    /** A page was read to its end. It counts once in each round through the Qur'an. */
    fun read(page: Int) {
        val quran = quran.value ?: return
        val ayahs = quran.ayahsOfPage(page).count()
        val before = practice.value
        if (page in before.pages) return
        practices.update { practice ->
            practice.readPage(page, Quran.PAGES).change(today()) { copy(ayahs = this.ayahs + ayahs, pages = pages + 1) }
        }
        ReadingNews.between(quran, before, practice.value, today())?.let { news = it }
    }

    fun forget(page: Int) = practices.update { it.copy(pages = it.pages - page) }

    fun toggleSaved(kind: SavedKind, id: Int) =
        practices.update { it.toggleSaved(kind, id, System.currentTimeMillis()) }
}
