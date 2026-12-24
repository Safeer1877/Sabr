package app.sabr.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.core.quran.Quran
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.WindowColors
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.screens.Chevron
import app.sabr.ui.screens.Paragraph
import app.sabr.ui.screens.PlacePage
import app.sabr.ui.screens.RowGroup
import app.sabr.ui.screens.SectionTitle
import app.sabr.ui.screens.SettingRow
import app.sabr.ui.screens.UnderStage
import app.sabr.ui.screens.placeTop
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace

class QuranActions(
    /** Opens the reader at an ayah, or where the user stopped. */
    val onRead: (Int?) -> Unit = {},
    val onFind: () -> Unit = {},
    val onHadith: () -> Unit = {},
    val onKept: () -> Unit = {},
)

/** The place of the Qur'an: the book that turns as the user reads, and the way back into it. */
@Composable
fun QuranScreen(
    quran: Quran?,
    practice: Practice,
    actions: QuranActions,
    scroll: ScrollState = rememberScrollState(),
) {
    PlacePage(scroll) {
        BookSpace { actions.onRead(null) }
        val last = practice.lastAyah
        if (quran == null || last == 0) {
            UnderStage(stringResource(R.string.quran_begin), stringResource(R.string.quran_begin_detail))
        } else {
            val page = quran.page(last)
            UnderStage(placeOf(quran, last), stringResource(R.string.quran_page_part, page, quran.juz(last)))
        }
        PrimaryButton(
            text = stringResource(if (last == 0) R.string.quran_start else R.string.quran_continue),
            onClick = { actions.onRead(null) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md)
                .testTag(TestTags.QURAN_READ),
        )
        RowGroup {
            SettingRow(
                title = stringResource(R.string.quran_find),
                detail = stringResource(R.string.quran_find_detail),
                onClick = actions.onFind,
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.hadith_find),
                detail = stringResource(R.string.hadith_find_detail),
                onClick = actions.onHadith,
                trailing = { Chevron() },
                modifier = Modifier.testTag(TestTags.HADITH_OPEN),
            )
            val kept = practice.saved.size
            SettingRow(
                title = stringResource(R.string.kept_title),
                detail = if (kept == 0) {
                    stringResource(R.string.kept_none)
                } else {
                    pluralStringResource(R.plurals.kept_count, kept, kept)
                },
                onClick = actions.onKept,
                trailing = { Chevron() },
            )
        }
        SectionTitle(stringResource(R.string.quran_journey))
        val read = practice.pages.size
        Paragraph(
            when {
                read > 0 -> pluralStringResource(R.plurals.quran_pages_read, read, read, Quran.PAGES)
                practice.rounds > 0 ->
                    pluralStringResource(R.plurals.quran_rounds, practice.rounds, practice.rounds)
                else -> stringResource(R.string.quran_journey_empty)
            },
        )
        if (quran != null) PagesOfLight(quran, practice.pages) { actions.onRead(quran.ayahsOfPage(it).first) }
    }
}

/** The book floats here. A tap opens it. */
@Composable
private fun BookSpace(onOpen: () -> Unit) {
    val stage = LocalWindowStage.current
    val feedback = rememberTapFeedback()
    val top = placeTop()
    val label = stringResource(R.string.quran_open)
    StageSpace(
        above = top,
        modifier = Modifier
            .pointerInput(stage, top, onOpen) {
                detectTapGestures { finger ->
                    feedback()
                    stage.drop(finger.x / density, finger.y / density + top.value, OPEN_DROP)
                    onOpen()
                }
            }
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    onOpen()
                    true
                }
            },
    )
}

/**
 * The whole Qur'an as 604 small lights, one row for each of its thirty parts, from right to left. A page
 * that was read glows, so the way through it fills with light in whatever order it is read. A tap on a light opens its page.
 */
@Composable
private fun PagesOfLight(quran: Quran, read: Set<Int>, onOpen: (Int) -> Unit) {
    val colors = LocalWindowColors.current
    val rows = remember(quran) { (1..Quran.PARTS).map(quran::pagesOfJuz) }
    val widest = rows.maxOf { it.count() }
    val description = pluralStringResource(R.plurals.quran_pages_read, read.size, read.size, Quran.PAGES)
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .height((ROW * Quran.PARTS).dp)
            .pointerInput(rows, onOpen) {
                detectTapGestures { finger ->
                    val row = rows[(finger.y / size.height * rows.size).toInt().coerceIn(rows.indices)]
                    val place = ((1f - finger.x / size.width) * widest).toInt()
                    onOpen((row.first + place).coerceAtMost(row.last))
                }
            }
            .clearAndSetSemantics { contentDescription = description },
    ) {
        rows.forEachIndexed { line, pages ->
            pages.forEachIndexed { place, page ->
                val x = size.width * (1f - (place + HALF) / widest)
                drawPageLight(Offset(x, size.height * (line + HALF) / rows.size), page in read, colors)
            }
        }
    }
}

@Suppress("MagicNumber")
private fun DrawScope.drawPageLight(centre: Offset, isRead: Boolean, colors: WindowColors) {
    val leaf = Size(6.5.dp.toPx(), 9.dp.toPx())
    val corner = centre - Offset(leaf.width / 2, leaf.height / 2)
    if (!isRead) {
        drawRect(colors.ink.copy(alpha = 0.3f), corner, leaf, style = Stroke(1.dp.toPx()))
        return
    }
    val reach = 11.dp.toPx()
    drawCircle(
        Brush.radialGradient(listOf(colors.light.copy(alpha = 0.75f), colors.light.copy(alpha = 0f)), centre, reach),
        reach,
        centre,
    )
    drawRect(if (colors.isDark) colors.light else colors.ink, corner, leaf)
}

private const val OPEN_DROP = 0.8f
private const val ROW = 19
private const val HALF = 0.5f
