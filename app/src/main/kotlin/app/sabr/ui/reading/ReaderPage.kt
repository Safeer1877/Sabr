package app.sabr.ui.reading

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.quran.Quran
import app.sabr.core.quran.Sura
import app.sabr.core.quran.WordPlace
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.edgeFade
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** One stretch of the open book. */
sealed interface BookRow {
    val page: Int

    class Head(val sura: Sura, override val page: Int) : BookRow

    class Text(val ayahs: IntRange, override val page: Int) : BookRow

    class End(override val page: Int) : BookRow
}

/** Some [pages], or all, laid out one below the other. With a meaning under it every ayah stands alone. */
class BookRows(quran: Quran, hasMeaning: Boolean, pages: IntRange, hasEnds: Boolean) {
    val rows: List<BookRow>
    private val ofAyah = HashMap<Int, Int>()

    init {
        val all = ArrayList<BookRow>()
        for (page in pages) {
            var ayah = quran.ayahsOfPage(page).first
            val last = quran.ayahsOfPage(page).last
            while (ayah <= last) {
                val sura = quran.sura(ayah)
                if (ayah == sura.first) all += BookRow.Head(sura, page)
                val end = if (hasMeaning) ayah else minOf(last, sura.last)
                for (one in ayah..end) ofAyah[one] = all.size
                all += BookRow.Text(ayah..end, page)
                ayah = end + 1
            }
            if (hasEnds) all += BookRow.End(page)
        }
        rows = all
    }

    fun of(ayah: Int): Int = ofAyah[ayah] ?: 0
}

/** What can be asked of the book on the screen, whether it scrolls or its pages are turned. */
class BookView(val book: BookRows, val list: LazyListState, private val textTop: Float) {
    val layouts = LitLayouts()

    /** The page that most of the screen is given to. */
    val page: Int
        get() = list.layoutInfo.run {
            val eye = viewportStartOffset + (viewportEndOffset - viewportStartOffset) * EYE
            val item = visibleItemsInfo.firstOrNull { it.offset + it.size > eye } ?: visibleItemsInfo.lastOrNull()
            book.rows[item?.index ?: list.firstVisibleItemIndex].page
        }

    val firstAyah: Int
        get() = list.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { book.rows[it.index] as? BookRow.Text }?.ayahs?.first
            ?: (book.rows.first { it is BookRow.Text } as BookRow.Text).ayahs.first

    fun isEndInView(page: Int): Boolean = !list.canScrollForward ||
        list.layoutInfo.visibleItemsInfo.any { row -> book.rows[row.index].let { it is BookRow.End && it.page == page } }

    /** Where the line at [place] stands, from 0 at the top to 1 at the foot. Null when it is not on the screen. */
    fun heightOf(place: WordPlace): Float? {
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == book.of(place.ayah) } ?: return null
        val line = layouts.lineAt(place) ?: return null
        val viewport = list.layoutInfo.run { viewportEndOffset - viewportStartOffset }
        return if (viewport == 0) null else (row.offset + textTop + line) / viewport
    }

    /** Moves the page until the line at [place] stands [at] this height. */
    suspend fun bring(place: WordPlace, at: Float, isSmooth: Boolean) {
        if (heightOf(place) == null) list.scrollToItem(book.of(place.ayah))
        val now = withTimeoutOrNull(PATIENCE_MILLIS) { snapshotFlow { heightOf(place) }.filterNotNull().first() } ?: return
        val viewport = list.layoutInfo.run { viewportEndOffset - viewportStartOffset }
        val way = (now - at) * viewport
        if (isSmooth) list.animateScrollBy(way, spring(stiffness = Spring.StiffnessVeryLow)) else list.scrollBy(way)
    }

    /**
     * Lets the page rise until the line at [place] stands [at] this height, as if a hand moved it along: never
     * with a jerk, and without beginning anew when the light goes on meanwhile. A finger on the page stops it.
     */
    suspend fun glide(place: () -> WordPlace, at: Float) = list.scroll {
        var last = withFrameNanos { it }
        var isMoving = true
        while (isMoving) {
            val now = withFrameNanos { it }
            val seconds = ((now - last) / NANOS).coerceAtMost(LONGEST_FRAME)
            last = now
            val viewport = list.layoutInfo.run { viewportEndOffset - viewportStartOffset }
            val way = heightOf(place())?.let { (it - at) * viewport } ?: 0f
            // A spring that comes to rest without swinging.
            speed += (way * PULL * PULL - speed * PULL * 2) * seconds
            val step = speed * seconds
            val hasArrived = abs(way) < 1f && abs(speed) < SLOWEST
            isMoving = !hasArrived && (step == 0f || scrollBy(step) != 0f)
        }
        speed = 0f
    }

    private var speed = 0f

    private companion object {
        const val NANOS = 1e9f
        const val LONGEST_FRAME = 0.04f
        const val PULL = 6f
        const val SLOWEST = 12f
        const val EYE = 0.4f
        const val PATIENCE_MILLIS = 1_500L
    }
}

@Composable
fun rememberBookView(rows: BookRows, start: Int, hasMeaning: Boolean): BookView {
    val top = with(LocalDensity.current) { (if (hasMeaning) MEANING_TOP else 0).dp.toPx() }
    val list = rememberSaveable(rows, saver = LazyListState.Saver) { LazyListState(rows.of(start)) }
    return remember(rows, list) { BookView(rows, list, top) }
}

/** The page under the reader's eyes. With a translation it goes ayah by ayah; without one the Arabic flows. */
@Composable
fun BookText(book: OpenBook, view: BookView, recited: Int, sizeSp: Int, guide: PageGuide, pages: PagesRead) {
    val quran = book.quran
    LazyColumn(
        state = view.list,
        modifier = Modifier
            .fillMaxSize()
            .edgeFade(top = 14.dp, bottom = 26.dp),
        contentPadding = PaddingValues(top = Spacing.md, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items(view.book.rows, contentType = { it::class }) { row ->
            when (row) {
                is BookRow.Head -> SuraHead(quran, row.sura, sizeSp)
                is BookRow.End -> PageEnd(row.page, pages)
                is BookRow.Text -> when {
                    book.translation != null -> WithMeaning(book, row.ayahs, recited, sizeSp, guide, view.layouts)
                    guide.isLit -> LitAyahs(
                        quran,
                        row.ayahs,
                        guide,
                        view.layouts,
                        sizeSp,
                        Modifier.textMargin(),
                        recited,
                    )
                    else -> Flowing(quran, row.ayahs, recited, sizeSp, view.layouts, guide.onAyah)
                }
            }
        }
        book.credit?.takeIf { book.translation != null }?.let { item { Credit(it) } }
    }
}

/** Which pages were read in this round, how far the one under way is, and what a tap on its light does. */
class PagesRead(val read: Set<Int>, val share: (Int) -> Float, val onPage: (Int) -> Unit)

/** The end of a page of the mushaf in the one long page: its number between two lines, and its light. */
@Composable
private fun PageEnd(page: Int, pages: PagesRead) {
    val colors = LocalWindowColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        LineOfLight(colors.light, Modifier.weight(1f))
        PageLight(
            share = if (page in pages.read) 1f else pages.share(page),
            label = stringResource(R.string.quran_page, page),
            onClick = { pages.onPage(page) },
        )
        LineOfLight(colors.light, Modifier.weight(1f))
    }
}

private fun Modifier.textMargin() = fillMaxWidth().padding(horizontal = PAGE_SIDE.dp)

/** Where a sura begins: its name between two lines of light, and the opening words. */
@Composable
private fun SuraHead(quran: Quran, sura: Sura, sizeSp: Int) {
    val colors = LocalWindowColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LineOfLight(colors.light)
        Text(
            sura.arabic,
            style = quranStyle(sizeSp + HEAD_LARGER).copy(textAlign = TextAlign.Center),
            modifier = Modifier.semantics { heading() },
        )
        if (isLatin()) {
            Text(sura.latin, style = MaterialTheme.typography.titleMedium)
            Text(sura.english, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
        }
        LineOfLight(colors.light, Modifier.padding(top = Spacing.md).fillMaxWidth())
        quran.opening(sura.first)?.let {
            Text(
                it,
                style = quranStyle(sizeSp).copy(textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = Spacing.md),
            )
        }
    }
}

@Composable
private fun LineOfLight(light: Color, modifier: Modifier = Modifier.fillMaxWidth()) {
    Canvas(modifier.height(2.dp)) {
        val clear = light.copy(alpha = 0f)
        drawLine(
            Brush.horizontalGradient(listOf(clear, light, clear)),
            Offset(0f, center.y),
            Offset(size.width, center.y),
            strokeWidth = size.height,
        )
    }
}

/** Ayah after ayah, as on a printed page. Each one can be tapped. */
@Composable
private fun Flowing(
    quran: Quran,
    ayahs: IntRange,
    recited: Int,
    sizeSp: Int,
    layouts: LitLayouts,
    onAyah: (Int) -> Unit,
) {
    val colors = LocalWindowColors.current
    val lit = remember(quran, ayahs) { LitText(quran, ayahs) }
    DisposableEffect(lit) { onDispose { layouts.remove(lit) } }
    val text = remember(quran, ayahs, recited, colors.ink, onAyah) {
        buildAnnotatedString {
            ayahs.forEach { ayah ->
                val glow = if (ayah == recited) {
                    SpanStyle(
                        background = colors.light.copy(alpha = RECITED),
                    )
                } else {
                    SpanStyle()
                }
                val link = LinkAnnotation.Clickable("$ayah", TextLinkStyles(glow)) { onAyah(ayah) }
                withLink(link) { appendAyah(quran, ayah) }
                if (ayah != ayahs.last) append(' ')
            }
        }
    }
    Text(
        text,
        inlineContent = remember(sizeSp) { ayahSigns(sizeSp) },
        style = quranStyle(sizeSp),
        onTextLayout = { layouts.put(lit, it) },
        modifier = Modifier.textMargin(),
    )
}

@Composable
private fun WithMeaning(
    book: OpenBook,
    ayahs: IntRange,
    recited: Int,
    sizeSp: Int,
    guide: PageGuide,
    layouts: LitLayouts,
) {
    val colors = LocalWindowColors.current
    val ayah = ayahs.first
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (ayah == recited) colors.light.copy(alpha = RECITED) else Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ayah_open)) { guide.onAyah(ayah) }
            .padding(horizontal = 18.dp, vertical = MEANING_TOP.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (guide.isLit) {
            LitAyahs(book.quran, ayahs, guide, layouts, sizeSp, Modifier.fillMaxWidth())
        } else {
            Text(
                remember(ayah) { buildAnnotatedString { appendAyah(book.quran, ayah) } },
                inlineContent = remember(sizeSp) { ayahSigns(sizeSp) },
                style = quranStyle(sizeSp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        book.translation?.let {
            Text(
                withQuietNotes(it[ayah].text),
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Credit(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = LocalWindowColors.current.inkSoft,
    textAlign = TextAlign.Center,
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
)

const val RECITED = 0.3f
private const val HEAD_LARGER = 4
private const val PAGE_SIDE = 22
private const val MEANING_TOP = 10
