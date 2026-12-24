package app.sabr.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sabr.R
import app.sabr.content.BookLibrary
import app.sabr.content.ReaderLook
import app.sabr.core.feed.Card
import app.sabr.core.feed.DailyCards
import app.sabr.core.hadith.Hadiths
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.core.quran.Translation
import app.sabr.ui.reading.FindActions
import app.sabr.ui.reading.FindPlace
import app.sabr.ui.reading.FindScreen
import app.sabr.ui.reading.KeptScreen
import app.sabr.ui.reading.MomentActions
import app.sabr.ui.reading.MomentScreen
import app.sabr.ui.reading.OpenBook
import app.sabr.ui.reading.QuranActions
import app.sabr.ui.reading.QuranScreen
import app.sabr.ui.reading.ReaderActions
import app.sabr.ui.reading.ReaderScreen
import app.sabr.ui.reading.ReadingViewModel
import app.sabr.ui.reading.RecitationActions
import app.sabr.ui.reading.RecitersScreen
import app.sabr.ui.reading.TranslationsScreen
import app.sabr.ui.reading.Waiting
import java.time.ZoneId

@Composable
internal fun QuranPlace(viewModel: MainViewModel, scroll: ScrollState, reading: ReadingViewModel = viewModel()) {
    val quran by reading.quran.collectAsStateWithLifecycle()
    val practice by reading.practice.collectAsStateWithLifecycle()
    val find = { isHadith: Boolean ->
        reading.question = ""
        reading.isAskingHadith = isHadith
        viewModel.navigate(Destination.FIND)
    }
    QuranScreen(
        quran,
        practice,
        QuranActions(
            onRead = {
                reading.open(it, Destination.QURAN)
                viewModel.navigate(Destination.READER)
            },
            onFind = { find(false) },
            onHadith = { find(true) },
            onKept = { viewModel.navigate(Destination.KEPT) },
        ),
        scroll,
    )
}

/** Everything that opens from the place of the Qur'an, and the daily moment. */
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
        else -> Lists(screen, rememberFindPlace(quran, look, reading), viewModel, reading)
    }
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
    val start = remember { reading.ayah }
    ReaderScreen(
        book = book ?: return Waiting(),
        startAt = start,
        practice = practice,
        look = look,
        recitation = recitation,
        actions = ReaderActions(
            onStopAt = reading::stopAt,
            onRead = reading::read,
            onForget = reading::forget,
            onKeep = { reading.toggleSaved(SavedKind.AYAH, it) },
            onLook = reading::changeLook,
            onTranslations = { viewModel.navigate(Destination.TRANSLATIONS) },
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
        onHadith = { reading.isAskingHadith = it },
        onAyah = {
            reading.open(it, here)
            viewModel.navigate(Destination.READER)
        },
        isKept = { practice.isSaved(SavedKind.HADITH, it.id) },
        onKeep = { reading.toggleSaved(SavedKind.HADITH, it.id) },
        onBack = { viewModel.navigate(Destination.QURAN) },
    )
    if (screen == Screen.KEPT) {
        KeptScreen(place, practice, reading::toggleSaved, actions)
    } else {
        FindScreen(place, reading.question, reading.isAskingHadith, actions)
    }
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
    // The cards stay as they were when the page was opened, whatever is written or whichever day begins.
    val day = remember { today() }
    val hardest = remember { journey.pattern(ZoneId.systemDefault()).trigger }
    val today by produceState<Pair<Hadiths, List<Card>>?>(null, place.language) {
        val hadiths = place.books.hadiths(place.language)
        value = hadiths to DailyCards.of(day, hardest, place.books.topics(), place.quran, hadiths)
    }
    val (hadiths, cards) = today ?: return Waiting()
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
