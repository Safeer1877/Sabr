package app.sabr.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.WindowColors
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SoftButton
import app.sabr.ui.reading.quranStyle
import app.sabr.ui.reading.withQuietNotes
import app.sabr.ui.today

/** How the first of today's cards begins: enough to want to read on, and never cut within a sentence. */
class WordsOfToday(val text: String, val source: String, val isQuran: Boolean)

/**
 * What Home is for: the words of the day, and a light for each of the last seven days the user was here. A
 * day without light is only dark. Nothing is lost by it, and nothing is said about it.
 */
@Composable
fun MomentOfToday(practice: Practice, words: WordsOfToday?, isMain: Boolean, onOpen: () -> Unit) {
    val colors = LocalWindowColors.current
    val today = today()
    val hadMoment = practice.on(today).hadMoment
    val hasRoom = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value } >= ROOMY
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (words != null && hasRoom) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                if (words.isQuran) AnnotatedString(words.text.keepingMarks()) else withQuietNotes(words.text),
                style = when {
                    words.isQuran -> quranStyle(QURAN_SIZE)
                    else -> MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content)
                },
                textAlign = TextAlign.Center,
            )
            Text(
                words.source,
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSoft,
                textAlign = TextAlign.Center,
            )
        }
        WeekOfLights(practice, today, hadMoment)
        val label = stringResource(if (hadMoment) R.string.moment_open_again else R.string.moment_open_today)
        val wide = Modifier.fillMaxWidth().testTag(TestTags.MOMENT_OPEN)
        if (isMain && !hadMoment) PrimaryButton(label, onOpen, wide) else SoftButton(label, onOpen, wide)
    }
}

@Composable
private fun WeekOfLights(practice: Practice, today: Long, hadMoment: Boolean) {
    val colors = LocalWindowColors.current
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val visits = practice.visitsInARow(today)
    val spoken = pluralStringResource(R.plurals.visits_in_a_row, visits, visits)
    val week = practice.week(today)
    Canvas(Modifier.size(width = 168.dp, height = 28.dp).clearAndSetSemantics { contentDescription = spoken }) {
        week.forEachIndexed { index, isLit ->
            val along = size.width * (index + HALF) / week.size
            val place = Offset(if (isRightToLeft) size.width - along else along, center.y)
            drawDay(place, isLit, isOpen = index == week.lastIndex && !hadMoment, colors)
        }
    }
}

/** One day. Today keeps a ring around it until its moment was seen. */
@Suppress("MagicNumber")
private fun DrawScope.drawDay(place: Offset, isLit: Boolean, isOpen: Boolean, colors: WindowColors) {
    if (isLit) {
        val halo = 10.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(colors.light.copy(alpha = 0.85f), colors.light.copy(alpha = 0f)), place, halo),
            halo,
            place,
        )
    }
    val ink = if (isLit) (if (colors.isDark) colors.light else colors.ink) else colors.ink.copy(alpha = 0.26f)
    drawCircle(ink, (if (isLit) 4f else 2.5f).dp.toPx(), place)
    if (isOpen) drawCircle(colors.ink, 7.5.dp.toPx(), place, style = Stroke(1.5.dp.toPx()))
}

private const val HALF = 0.5f
private const val QURAN_SIZE = 24

/** On a lower screen the words wait behind the button. */
private const val ROOMY = 780
