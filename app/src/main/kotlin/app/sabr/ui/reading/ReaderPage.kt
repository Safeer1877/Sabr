package app.sabr.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.edgeFade

/** Which page this is, the ayah the reader came for, and the one that is being recited. */
class PagePlace(val page: Int, val startAt: Int, val recited: Int)

/** One page. With a translation it goes ayah by ayah; without one the Arabic flows. */
@Composable
fun ReaderPage(book: OpenBook, place: PagePlace, sizeSp: Int, onAyah: (Int) -> Unit) {
    val quran = book.quran
    val ayahs = quran.ayahsOfPage(place.page)
    val parts = remember(quran, place.page) { ayahs.groupBy { quran.sura(it) }.toList() }
    val rows = remember(parts, book.translation == null) {
        parts.flatMap { (sura, inside) ->
            val head = listOfNotNull(Row.Head(sura).takeIf { inside.first() == sura.first })
            head + if (book.translation == null) listOf(Row.Flow(inside)) else inside.map { Row.Flow(listOf(it)) }
        }
    }
    val holder = { ayah: Int -> rows.indexOfFirst { it is Row.Flow && ayah in it.ayahs } }
    val list = rememberLazyListState(
        if (place.startAt in ayahs && place.startAt != ayahs.first) holder(place.startAt).coerceAtLeast(0) else 0,
    )
    LaunchedEffect(place.recited) {
        if (place.recited in ayahs && book.translation != null) list.animateScrollToItem(holder(place.recited))
    }
    LazyColumn(
        state = list,
        modifier = Modifier
            .fillMaxSize()
            .edgeFade(top = 14.dp, bottom = 26.dp),
        contentPadding = PaddingValues(top = Spacing.md, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items(rows) { row ->
            when (row) {
                is Row.Head -> SuraHead(quran, row.sura, sizeSp)
                is Row.Flow ->
                    if (book.translation == null) {
                        Flowing(quran, row.ayahs, place.recited, sizeSp, onAyah)
                    } else {
                        WithMeaning(book, row.ayahs.first(), place.recited, sizeSp, onAyah)
                    }
            }
        }
        if (book.credit != null) item { Credit(book.credit) }
    }
}

private sealed interface Row {
    class Head(val sura: Sura) : Row

    class Flow(val ayahs: List<Int>) : Row
}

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
        LineOfLight(colors.light, Modifier.padding(top = Spacing.md))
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
private fun LineOfLight(light: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(2.dp)) {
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
private fun Flowing(quran: Quran, ayahs: List<Int>, recited: Int, sizeSp: Int, onAyah: (Int) -> Unit) {
    val colors = LocalWindowColors.current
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
                append(' ')
            }
        }
    }
    Text(
        text,
        inlineContent = remember(sizeSp) { ayahSigns(sizeSp) },
        style = quranStyle(sizeSp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_SIDE.dp),
    )
}

@Composable
private fun WithMeaning(book: OpenBook, ayah: Int, recited: Int, sizeSp: Int, onAyah: (Int) -> Unit) {
    val colors = LocalWindowColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (ayah == recited) colors.light.copy(alpha = RECITED) else Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ayah_open)) { onAyah(ayah) }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            remember(ayah) { buildAnnotatedString { appendAyah(book.quran, ayah) } },
            inlineContent = remember(sizeSp) { ayahSigns(sizeSp) },
            style = quranStyle(sizeSp),
            modifier = Modifier.fillMaxWidth(),
        )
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

private const val RECITED = 0.3f
private const val HEAD_LARGER = 4
private const val PAGE_SIDE = 22
