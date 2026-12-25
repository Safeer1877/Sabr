package app.sabr.ui.feed

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sabr.appContainer
import app.sabr.core.feed.DailyCards
import app.sabr.core.feed.FeedCard
import app.sabr.core.feed.HadithFeed
import app.sabr.core.feed.HadithTaste
import app.sabr.core.feed.Signal
import app.sabr.core.hadith.Hadiths
import app.sabr.sound.BedPlayer
import app.sabr.ui.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import kotlin.random.Random

/** The cards of one visit, in the order they come. [scenes] says what lives behind each of them. */
class Feed(val hadiths: Hadiths, val cards: List<FeedCard>, val language: String, val hasMore: Boolean) {
    val scenes: List<SceneKind> = scenesFor(cards)
}

/** Puts the feed together, and lets it learn from what the user does with it. All of it stays on the phone. */
class FeedViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    private val books = container.books
    val bed: BedPlayer = container.bed
    private val tastes = container.taste
    val taste: StateFlow<HadithTaste> = tastes.value

    /** What was chosen on the place of the hadiths. Empty means: whatever fits this user. */
    var needs by mutableStateOf(emptySet<String>())
    var feed by mutableStateOf<Feed?>(null)
        private set

    /** The cards that were already there, on this visit. */
    private val shown = mutableSetOf<Int>()
    private var job: Job? = null

    /** Begins anew with what is chosen now. */
    fun open(language: String) {
        job?.cancel()
        shown.clear()
        feed = null
        if (needs.isNotEmpty()) tastes.update { it.learn(needs, Signal.CHOSEN, today()) }
        add(language)
    }

    /** Puts it together again when the app was closed in between, or speaks another language now. */
    fun keep(language: String) {
        val isOnItsWay = feed == null && job?.isActive == true
        if (!isOnItsWay && feed?.language != language) open(language)
    }

    fun more() = feed?.let { add(it.language) }

    private fun add(language: String) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val engine = books.feed(language)
            val next = withContext(Dispatchers.Default) { engine.next(HadithFeed.PART) }
            shown += next.map { it.id }
            val before = feed?.takeIf { it.language == language }?.cards.orEmpty()
            val hasMore = withContext(Dispatchers.Default) { engine.next(1).isNotEmpty() }
            feed = Feed(books.hadiths(language), before + next, language, hasMore)
        }
    }

    private fun HadithFeed.next(count: Int): List<FeedCard> = if (needs.isEmpty()) {
        val hardest = container.journeys.value.value.pattern(ZoneId.systemDefault()).trigger
        forYou(taste.value, DailyCards.helpful(hardest), shown.toSet(), count, Random.Default)
    } else {
        forNeeds(needs, taste.value, shown.toSet(), count)
    }

    fun learn(card: FeedCard, signal: Signal) {
        viewModelScope.launch {
            val subjects = books.feed(feed?.language ?: return@launch).subjectsOf(card.id) + card.subject
            tastes.update { it.learn(subjects, signal, today()) }
        }
    }

    fun saw(card: FeedCard) = tastes.update { it.see(card.id, today()) }

    fun toggleLike(card: FeedCard) {
        if (card.id !in taste.value.liked) learn(card, Signal.LIKED)
        tastes.update { it.toggleLike(card.id) }
    }

    /**
     * Takes the card away, and with it the others about the same that would still have come. Whoever chose
     * the subject keeps those others.
     */
    fun less(card: FeedCard) {
        learn(card, Signal.NOT_NOW)
        val now = feed ?: return
        val at = now.cards.indexOf(card)
        val rest = now.cards.filterIndexed { index, other ->
            index < at || other != card && (other.subject != card.subject || card.subject in needs)
        }
        feed = Feed(now.hadiths, rest, now.language, now.hasMore)
    }

    fun setLearning(isOn: Boolean) = tastes.update { it.copy(isLearning = isOn) }

    fun forget() = tastes.update { it.forget() }
}
