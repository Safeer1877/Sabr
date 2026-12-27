package app.sabr.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sabr.R
import app.sabr.content.BookLibrary
import app.sabr.content.ReaderLook
import app.sabr.core.feed.Card
import app.sabr.core.feed.DailyCards
import app.sabr.core.feed.Signal
import app.sabr.core.hadith.Hadith
import app.sabr.core.hadith.Hadiths
import app.sabr.core.journey.Journey
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.core.quran.Translation
import app.sabr.core.quran.beginning
import app.sabr.ui.feed.FeedActions
import app.sabr.ui.feed.FeedScreen
import app.sabr.ui.feed.FeedState
import app.sabr.ui.feed.FeedViewModel
import app.sabr.ui.reading.AskScreen
import app.sabr.ui.reading.FindActions
import app.sabr.ui.reading.FindPlace
import app.sabr.ui.reading.FindScreen
import app.sabr.ui.reading.HadithActions
import app.sabr.ui.reading.HadithScreen
import app.sabr.ui.reading.KeptScreen
import app.sabr.ui.reading.MomentActions
import app.sabr.ui.reading.MomentScreen
import app.sabr.ui.reading.OpenBook
import app.sabr.ui.reading.QuranActions
import app.sabr.ui.reading.QuranScreen
import app.sabr.ui.reading.ReaderActions
import app.sabr.ui.reading.ReaderScreen
import app.sabr.ui.reading.ReaderState
import app.sabr.ui.reading.ReadingViewModel
import app.sabr.ui.reading.RecitationActions
import app.sabr.ui.reading.RecitersScreen
import app.sabr.ui.reading.TranslationsScreen
import app.sabr.ui.reading.Waiting
import app.sabr.ui.reading.WayActions
import app.sabr.ui.reading.WayScreen
import app.sabr.ui.reading.placeOf
import app.sabr.ui.reading.sourceOf
import app.sabr.ui.screens.WordsOfToday
import java.time.ZoneId
import kotlin.random.Random

@Composable
internal fun QuranPlace(viewModel: MainViewModel, scroll: ScrollState, reading: ReadingViewModel = viewModel()) {
    val quran by reading.quran.collectAsStateWithLifecycle()
    val practice by reading.practice.collectAsStateWithLifecycle()
    QuranScreen(
        quran,
        practice,
        QuranActions(
            onRead = {
                reading.open(it, Destination.QURAN)
                viewModel.navigate(Destination.READER)
            },
            onFind = {
                reading.question = ""
                viewModel.navigate(Destination.FIND)
            },
            onWay = { viewModel.navigate(Destination.WAY) },
            onKept = {
                reading.shownKept = SavedKind.AYAH
                viewModel.navigate(Destination.KEPT)
            },
        ),
        scroll,
    )
}

@Composable
internal fun HadithPlace(
    viewModel: MainViewModel,
    scroll: ScrollState,
    reading: ReadingViewModel = viewModel(),
    feed: FeedViewModel = viewModel(),
) {
    val practice by reading.practice.collectAsStateWithLifecycle()
    val language = stringResource(R.string.content_language)
    HadithScreen(
        feed.needs,
        practice.saved.count { it.kind == SavedKind.HADITH },
        HadithActions(
            onChoose = { feed.needs = it },
            onShow = {
                feed.open(language)
                viewModel.navigate(Destination.FEED)
            },
            onAsk = {
                reading.question = ""
                viewModel.navigate(Destination.ASK)
            },
            onKept = {
                reading.shownKept = SavedKind.HADITH
                viewModel.navigate(Destination.KEPT)
            },
        ),
        scroll,
    )
}

/** Everything that opens from the places of the Qur'an and the hadiths, and the daily moment. */
@Composable
internal fun ReadingScreens(
    screen: Screen,
    viewModel: MainViewModel,
    companion: CompanionViewModel,
    reading: ReadingViewModel = viewModel(),
) {
    val quran = reading.quran.collectAsStateWithLifecycle().value ?: return Waiting()
    val look by reading.look.collectAsStateWithLifecycle()
    val go = viewModel::navigate
    when (screen) {
        Screen.READER -> Reader(quran, look, viewModel, reading)
        Screen.WAY -> Way(quran, viewModel, reading)
        Screen.TRANSLATIONS -> TranslationsScreen(
            books = reading.books,
            selected = look.meaningKey(stringResource(R.string.content_language)),
            onSelect = { key -> reading.changeLook { copy(translation = key) } },
            onBack = { go(Destination.READER) },
        )
        Screen.RECITERS -> RecitersScreen(
            selected = look.reciter,
            store = reading.recitations,
            onSelect = { voice -> reading.changeLook { copy(reciter = voice) } },
            onBack = { go(Destination.READER) },
        )
        Screen.MOMENT -> Moment(rememberFindPlace(quran, look, reading), viewModel, companion, reading)
        Screen.FEED -> FeedPage(rememberFindPlace(quran, look, reading), viewModel, reading)
        else -> Lists(screen, rememberFindPlace(quran, look, reading), viewModel, reading)
    }
}

@Composable
private fun Way(quran: Quran, viewModel: MainViewModel, reading: ReadingViewModel) {
    val practice by reading.practice.collectAsStateWithLifecycle()
    WayScreen(
        quran,
        practice,
        WayActions(
            onPage = { page ->
                reading.open(page?.let { quran.ayahsOfPage(it).first }, Destination.WAY)
                viewModel.navigate(Destination.READER)
            },
            onGoal = reading::changeGoal,
            onBack = { viewModel.navigate(Destination.QURAN) },
        ),
    )
}

@Composable
private fun Reader(quran: Quran, look: ReaderLook, viewModel: MainViewModel, reading: ReadingViewModel) {
    val practice by reading.practice.collectAsStateWithLifecycle()
    val recitation by reading.player.state.collectAsStateWithLifecycle()
    val language = stringResource(R.string.content_language)
    val key = look.meaningKey(language)
    val book by produceState<OpenBook?>(null, key, language) {
        val books = reading.books
        val info = books.translations.find { it.key == key }
        val translation = key?.let { books.translation(it) }
        value = OpenBook(
            quran = quran,
            translation = translation,
            credit = info?.title?.takeIf { translation != null },
            explanation = if (language == "ar") books.translation(BookLibrary.EXPLANATION) else null,
        )
    }
    ReaderScreen(
        book = book ?: return Waiting(),
        state = ReaderState(reading.light(quran), practice, look, recitation, reading.news),
        actions = ReaderActions(
            onStopAt = reading::stopAt,
            onRead = reading::read,
            onForget = reading::forget,
            onKeep = { reading.toggleSaved(SavedKind.AYAH, it) },
            onLook = reading::changeLook,
            onTranslations = { viewModel.navigate(Destination.TRANSLATIONS) },
            onNewsSeen = { reading.news = null },
            onReciters = { viewModel.navigate(Destination.RECITERS) },
            recitation = with(reading.player) { RecitationActions(::play, ::toggle, ::skip, ::repeat, ::close) },
            onBack = { viewModel.navigate(reading.returnsTo) },
        ),
    )
}

@Composable
private fun Lists(screen: Screen, place: FindPlace, viewModel: MainViewModel, reading: ReadingViewModel) {
    val practice by reading.practice.collectAsStateWithLifecycle()
    val here = Destination.valueOf(screen.name)
    val actions = FindActions(
        onQuestion = { reading.question = it },
        onAyah = {
            reading.open(it, here)
            viewModel.navigate(Destination.READER)
        },
        isKept = { practice.isSaved(SavedKind.HADITH, it.id) },
        onKeep = { reading.toggleSaved(SavedKind.HADITH, it.id) },
        onBack = {
            val isHadith = screen == Screen.ASK || screen == Screen.KEPT && reading.shownKept == SavedKind.HADITH
            viewModel.navigate(if (isHadith) Destination.HADITH else Destination.QURAN)
        },
    )
    when (screen) {
        Screen.KEPT -> KeptScreen(place, practice, reading.shownKept, reading::toggleSaved, actions)
        Screen.ASK -> AskScreen(place, reading.question, actions)
        else -> FindScreen(place, reading.question, actions)
    }
}

@Composable
private fun FeedPage(
    place: FindPlace,
    viewModel: MainViewModel,
    reading: ReadingViewModel,
    feed: FeedViewModel = viewModel(),
) {
    val practice by reading.practice.collectAsStateWithLifecycle()
    val taste by feed.taste.collectAsStateWithLifecycle()
    val bed by feed.bed.bed.collectAsStateWithLifecycle()
    LaunchedEffect(place.language) { feed.keep(place.language) }
    LifecycleResumeEffect(feed) {
        // Never under the Qur'an.
        if (!reading.player.state.value.isPlaying) feed.bed.start()
        onPauseOrDispose { feed.bed.stop() }
    }
    FeedScreen(
        place,
        FeedState(feed.feed, feed.needs, taste, practice, bed),
        FeedActions(
            onSaw = feed::saw,
            onLearn = feed::learn,
            onLike = feed::toggleLike,
            onKeep = { card ->
                if (!practice.isSaved(SavedKind.HADITH, card.id)) feed.learn(card, Signal.KEPT)
                reading.toggleSaved(SavedKind.HADITH, card.id)
            },
            onLess = feed::less,
            onMore = { feed.more() },
            onBed = { choice ->
                reading.player.close()
                feed.bed.choose(choice)
            },
            onLearning = feed::setLearning,
            onForget = feed::forget,
            onBack = { viewModel.navigate(Destination.HADITH) },
        ),
    )
}

@Composable
private fun Moment(
    place: FindPlace,
    viewModel: MainViewModel,
    companion: CompanionViewModel,
    reading: ReadingViewModel,
) {
    val practice by reading.practice.collectAsStateWithLifecycle()
    val journey by companion.journey.collectAsStateWithLifecycle()
    val (hadiths, cards) = rememberCardsOfToday(place, journey, reading.momentFirst) ?: return Waiting()
    val credit = place.books.translations.find { it.key == place.translationKey }?.title
    LaunchedEffect(Unit) { companion.visit() }
    MomentScreen(
        place,
        hadiths,
        cards,
        practice,
        credit,
        MomentActions(
            onKeep = reading::toggleSaved,
            onOpen = {
                reading.open(it, Destination.MOMENT)
                viewModel.navigate(Destination.READER)
            },
            onCard = { reading.momentCard = it },
            onSeen = { companion.changeToday { copy(hadMoment = true) } },
            onBack = { viewModel.navigate(reading.momentFrom) },
        ),
        startAt = remember { reading.momentCard },
    )
}

/** The cards stay as they were when the page was opened, whatever is written or whichever day begins. */
@Composable
private fun rememberCardsOfToday(place: FindPlace, journey: Journey, first: Card?): Pair<Hadiths, List<Card>>? {
    val day = remember { today() }
    val hardest = remember { journey.pattern(ZoneId.systemDefault()).trigger }
    val cards by produceState<Pair<Hadiths, List<Card>>?>(null, place.language) {
        val hadiths = place.books.hadiths(place.language)
        val ofDay = DailyCards.of(day, hardest, place.books.topics(), place.quran, hadiths)
        value = hadiths to DailyCards.after(first, ofDay)
    }
    return cards
}

/** How a card that is short enough for Home begins, another one at every visit. Null until it has been read. */
@Composable
internal fun rememberWordsOfToday(reading: ReadingViewModel): WordsOfToday? {
    LifecycleResumeEffect(reading) {
        reading.greetAgain()
        onPauseOrDispose { }
    }
    val quran = reading.quran.collectAsStateWithLifecycle().value ?: return null
    val look by reading.look.collectAsStateWithLifecycle()
    val place = rememberFindPlace(quran, look, reading)
    val visit = reading.homeVisit
    val words by produceState<HomeWords?>(null, place, visit) {
        // The translation is on its way. Choosing without it would leave every ayah out.
        if (place.language != "ar" && place.translation == null) return@produceState
        val hadiths = reading.books.hadiths(place.language)
        value = DailyCards.forHome(reading.books.topics(), quran, hadiths, Random(visit))
            .firstNotNullOfOrNull { place.wordsForHome(it, hadiths) }
    }
    val (card, text, hadith) = words ?: return null
    SideEffect { reading.homeCard = card }
    val source = if (card is Card.Ayah) placeOf(quran, card.number) else sourceOf(hadith ?: return null)
    return WordsOfToday(text, source, isQuran = card is Card.Ayah && place.language == "ar")
}

private data class HomeWords(val card: Card, val text: String, val hadith: Hadith?)

private fun FindPlace.wordsForHome(card: Card, hadiths: Hadiths): HomeWords? {
    val hadith = (card as? Card.OfHadith)?.let { hadiths[it.id] }
    val whole = when (card) {
        is Card.Ayah -> if (language == "ar") quran.beginning(card.number) else translation?.get(card.number)?.text
        is Card.OfHadith -> hadith?.text
    }
    val text = whole?.beginning(HOME_LETTERS)?.takeIf { it.length <= HOME_MOST } ?: return null
    return HomeWords(card, text, hadith)
}

/** Searching goes through a meaning in the user's language, even when they read the Arabic alone. */
@Composable
private fun rememberFindPlace(quran: Quran, look: ReaderLook, reading: ReadingViewModel): FindPlace {
    val language = stringResource(R.string.content_language)
    val key = look.meaningKey(language) ?: BookLibrary.usual(language)
    val translation by produceState<Translation?>(null, key) { value = key?.let { reading.books.translation(it) } }
    return remember(quran, key, translation, language) {
        FindPlace(reading.books, quran, key ?: BookLibrary.EXPLANATION, translation, language)
    }
}

/** The translation shown under the ayahs, or null when only the Arabic is wanted. */
private fun ReaderLook.meaningKey(language: String): String? = when (translation) {
    null -> BookLibrary.usual(language)
    ReaderLook.NONE -> null
    else -> translation
}

private const val HOME_LETTERS = 100

/** More than this does not fit between the days and the button. */
private const val HOME_MOST = 135
