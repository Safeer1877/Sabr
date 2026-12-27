package app.sabr.ui.reading

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.sabr.core.quran.Quran
import app.sabr.core.quran.WordPlace
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** The open book: one long page, or pages that are turned. The rest of the reader does not need to know which. */
sealed interface OpenView {
    val page: Int
    val firstAyah: Int

    fun isEndInView(page: Int): Boolean

    fun heightOf(place: WordPlace): Float?

    suspend fun bring(place: WordPlace, at: Float, isSmooth: Boolean)

    @Composable
    fun Show(text: @Composable (BookView) -> Unit)

    /** Keeps the line that is being read at the height where it reads best, line after line. */
    suspend fun glide(place: () -> WordPlace)

    /** Goes with the light, wherever it is led. */
    suspend fun follow(place: () -> WordPlace, isSmooth: Boolean) {
        val height = heightOf(place())
        when {
            height == null || height !in 0f..1f -> bring(place(), READING_HEIGHT, isSmooth)
            isSmooth -> glide(place)
            height > LOWEST -> bring(place(), READING_HEIGHT, isSmooth = false)
        }
    }
}

@Composable
fun rememberOpenView(book: OpenBook, light: ReadingLight, turnsPages: Boolean): OpenView {
    val start = remember(turnsPages) { light.place }
    val view = if (turnsPages) rememberTurnedPages(book, start) else rememberLongPage(book, start)
    LaunchedEffect(view) { view.bring(start, READING_HEIGHT, isSmooth = false) }
    return view
}

@Composable
private fun rememberLongPage(book: OpenBook, start: WordPlace): OpenView {
    val hasMeaning = book.translation != null
    val rows = remember(book.quran, hasMeaning) { BookRows(book.quran, hasMeaning, 1..Quran.PAGES, hasEnds = true) }
    val view = rememberBookView(rows, start.ayah, hasMeaning)
    return remember(view) { LongPage(view) }
}

private class LongPage(private val view: BookView) : OpenView {
    override val page: Int by derivedStateOf { view.page }
    override val firstAyah: Int get() = view.firstAyah

    override fun isEndInView(page: Int) = view.isEndInView(page)

    override fun heightOf(place: WordPlace) = view.heightOf(place)

    override suspend fun bring(place: WordPlace, at: Float, isSmooth: Boolean) = view.bring(place, at, isSmooth)

    override suspend fun glide(place: () -> WordPlace) = view.glide(place, READING_HEIGHT)

    @Composable
    override fun Show(text: @Composable (BookView) -> Unit) = text(view)
}

@Composable
private fun rememberTurnedPages(book: OpenBook, start: WordPlace): OpenView {
    val pager = rememberPagerState(book.quran.page(start.ayah) - 1) { Quran.PAGES }
    return remember(pager, book.quran, book.translation != null) { TurnedPages(book, pager, start) }
}

private class TurnedPages(
    private val book: OpenBook,
    private val pager: PagerState,
    private val start: WordPlace,
) : OpenView {
    private val views = mutableStateMapOf<Int, BookView>()
    override val page: Int by derivedStateOf { pager.currentPage + 1 }
    override val firstAyah: Int get() = book.quran.ayahsOfPage(page).first

    override fun isEndInView(page: Int) = views[page]?.list?.canScrollForward == false

    override fun heightOf(place: WordPlace): Float? =
        views[page]?.takeIf { book.quran.page(place.ayah) == page }?.heightOf(place)

    override suspend fun bring(place: WordPlace, at: Float, isSmooth: Boolean) {
        val wanted = book.quran.page(place.ayah)
        if (wanted != page) if (isSmooth) pager.animateScrollToPage(wanted - 1) else pager.scrollToPage(wanted - 1)
        // A page that fits, or a place near its top, stays as it lies.
        val view = snapshotFlow { views[wanted] }.filterNotNull().first()
        view.bring(place, at, isSmooth)
    }

    override suspend fun glide(place: () -> WordPlace) {
        views[page]?.glide(place, READING_HEIGHT)
    }

    @Composable
    override fun Show(text: @Composable (BookView) -> Unit) = HorizontalPager(
        pager,
        Modifier.fillMaxSize(),
        // The book opens on its right side, whichever way the rest of the app is read.
        reverseLayout = LocalLayoutDirection.current == LayoutDirection.Ltr,
        key = { it },
    ) { index ->
        val number = index + 1
        val hasMeaning = book.translation != null
        val rows = remember(
            book.quran,
            hasMeaning,
        ) { BookRows(book.quran, hasMeaning, number..number, hasEnds = false) }
        val view = rememberBookView(rows, start.ayah.takeIf { book.quran.page(it) == number } ?: 0, hasMeaning)
        DisposableEffect(view) {
            views[number] = view
            onDispose { if (views[number] === view) views -= number }
        }
        text(view)
    }
}

/** Where the line that is being read stands best: with room to look back, and more to look ahead. */
const val READING_HEIGHT = 0.3f
private const val LOWEST = 0.66f
