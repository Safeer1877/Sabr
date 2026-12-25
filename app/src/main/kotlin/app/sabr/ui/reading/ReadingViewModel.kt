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
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.ui.Destination
import app.sabr.ui.today
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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

    /** Where the reader opens. */
    var ayah by mutableIntStateOf(1)
        private set

    /** Where the reader, and the lists that belong to it, go back to. */
    var returnsTo by mutableStateOf(Destination.QURAN)
        private set

    /** Where the daily moment was opened from. */
    var momentFrom by mutableStateOf(Destination.HOME)
        private set
    var momentCard by mutableIntStateOf(0)
    var question by mutableStateOf("")

    /** Whether the list of what was kept shows ayahs or hadiths. */
    var shownKept by mutableStateOf(SavedKind.AYAH)

    init {
        viewModelScope.launch { mutableQuran.value = books.quran() }
    }

    /** Opens the reader at [at], or where the user stopped when it is null. */
    fun open(at: Int?, from: Destination) {
        ayah = at ?: practice.value.lastAyah.coerceAtLeast(1)
        returnsTo = from
    }

    fun openMoment(from: Destination) {
        momentFrom = from
        momentCard = 0
    }

    fun changeLook(change: ReaderLook.() -> ReaderLook) = container.reader.save(look.value.change())

    /** The place to come back to. */
    fun stopAt(at: Int) {
        ayah = at
        practices.update { it.copy(lastAyah = at) }
    }

    /** A page was read to its end. It counts once in each round through the Qur'an. */
    fun read(page: Int) {
        val quran = quran.value ?: return
        val ayahs = quran.ayahsOfPage(page).count()
        practices.update { practice ->
            if (page in practice.pages) {
                practice
            } else {
                practice.readPage(page, Quran.PAGES).change(today()) { copy(ayahs = this.ayahs + ayahs) }
            }
        }
    }

    fun forget(page: Int) = practices.update { it.copy(pages = it.pages - page) }

    fun toggleSaved(kind: SavedKind, id: Int) =
        practices.update { it.toggleSaved(kind, id, System.currentTimeMillis()) }
}
