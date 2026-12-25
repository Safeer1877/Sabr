package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.journey.Journey
import app.sabr.core.practice.Practice
import app.sabr.core.practice.Story
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.WindowColors
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.feed.rememberPicturePainter
import app.sabr.ui.feed.sharePictures
import app.sabr.ui.today
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop
import app.sabr.ui.window.stageShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class YearsActions(val onMove: () -> Unit = {}, val onBack: () -> Unit = {})

/**
 * The time with Sabr: the days one came by, the stations on the way, and what it all added up to. It is a
 * ladder with one person on it. Whoever comes back after a year finds it exactly as they left it.
 */
@Composable
fun YearsScreen(practice: Practice, journey: Journey, stars: Int, actions: YearsActions) {
    val story = remember(practice) { Story(practice, today()) }
    val scroll = rememberScrollState()
    BackHandler(onBack = actions.onBack)
    NumberInWindow(story.daysCame)
    ScreenColumn(scroll = scroll) {
        ScreenHeader(stringResource(R.string.years_title), actions.onBack)
        StageSpace(above = safeTop() + HEADER.dp, share = stageShare() - LOWER)
        val since = LocalDate.ofEpochDay(story.since).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
        UnderStage(
            pluralStringResource(R.plurals.years_days, story.daysCame),
            stringResource(R.string.years_since, since),
        )
        SectionTitle(stringResource(R.string.years_stations))
        Paragraph(stringResource(R.string.years_stations_detail))
        Stations(story)
        Sum(story, practice, journey, stars)
        ShareDays(story.daysCame)
        RowGroup {
            SettingRow(
                title = stringResource(R.string.move_title),
                detail = stringResource(R.string.move_row_detail),
                onClick = actions.onMove,
                trailing = { Chevron() },
            )
        }
    }
}

@Composable
private fun NumberInWindow(number: Int) {
    val stage = LocalWindowStage.current
    SideEffect { stage.count = number }
    DisposableEffect(stage) { onDispose { stage.count = null } }
}

/** The lights that were reached, and only the one that comes next: ten years are not a debt on the first day. */
@Composable
private fun Stations(story: Story) {
    val next = story.next
    val shown = story.reached + listOfNotNull(next)
    Column(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
        shown.forEachIndexed { index, days ->
            Station(
                title = stringResource(stationNames[Story.STATIONS.indexOf(days)]),
                detail = if (days == next) {
                    pluralStringResource(R.plurals.years_next, days - story.daysCame, days - story.daysCame)
                } else {
                    null
                },
                place = StationPlace(isFirst = index == 0, isLast = index == shown.lastIndex, isReached = days != next),
            )
        }
    }
}

private class StationPlace(val isFirst: Boolean, val isLast: Boolean, val isReached: Boolean)

@Composable
private fun Station(title: String, detail: String?, place: StationPlace) {
    val colors = LocalWindowColors.current
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = STATION.dp)
            .drawBehind {
                val inset = (Spacing.lg + 12.dp).toPx()
                drawStation(if (isRightToLeft) size.width - inset else inset, place, colors)
            }
            .padding(start = Spacing.lg + 44.dp, end = Spacing.lg, top = Spacing.sm, bottom = Spacing.sm)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (place.isReached) FontWeight.Bold else null,
                color = if (place.isReached) colors.ink else colors.inkSoft,
            )
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft) }
        }
    }
}

/** A light on a string. The string shines as far as one has come. */
@Suppress("MagicNumber")
private fun DrawScope.drawStation(x: Float, place: StationPlace, colors: WindowColors) {
    val shine = if (colors.isDark) colors.light else colors.ink
    val faint = colors.ink.copy(alpha = 0.26f)
    val wide = 2.5.dp.toPx()
    val room = 13.dp.toPx()
    val string = if (place.isReached) shine else faint
    if (!place.isFirst) drawLine(string, Offset(x, 0f), Offset(x, center.y - room), wide)
    if (!place.isLast) drawLine(shine, Offset(x, center.y + room), Offset(x, size.height), wide)
    val middle = Offset(x, center.y)
    if (place.isReached) {
        val halo = 18.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(colors.light.copy(alpha = 0.8f), colors.light.copy(alpha = 0f)), middle, halo),
            halo,
            middle,
        )
        drawCircle(shine, 7.dp.toPx(), middle)
    } else {
        drawCircle(colors.ink, 7.dp.toPx(), middle, style = Stroke(2.dp.toPx()))
    }
}

/** What there is nothing of yet is left out, so that a new user does not meet a row of zeros. */
@Composable
private fun Sum(story: Story, practice: Practice, journey: Journey, stars: Int) {
    val all = listOf(
        R.plurals.years_stars to stars,
        R.plurals.years_pages to story.pages,
        R.plurals.years_rounds to practice.rounds,
        R.plurals.years_dhikr to story.dhikr,
        R.plurals.years_overcame to journey.overcame,
    ).filter { it.second > 0 }
    if (all.isEmpty()) return
    SectionTitle(stringResource(R.string.years_sum))
    all.forEach { (words, number) ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "%,d".format(number),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.width(NUMBER.dp),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                pluralStringResource(words, number),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Paragraph(stringResource(R.string.years_sum_detail))
}

@Composable
private fun ShareDays(days: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val painter = rememberPicturePainter()
    val words = pluralStringResource(R.plurals.years_picture, days)
    var isBusy by remember { mutableStateOf(false) }
    PrimaryButton(
        stringResource(R.string.years_share),
        {
            isBusy = true
            scope.launch {
                context.sharePictures(listOf(withContext(Dispatchers.Default) { painter.paintDays(days, words) }))
                isBusy = false
            }
        },
        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg),
        enabled = !isBusy,
    )
    Paragraph(stringResource(R.string.years_share_detail))
}

/** In the order of [Story.STATIONS]. */
private val stationNames = listOf(
    R.string.station_1,
    R.string.station_7,
    R.string.station_30,
    R.string.station_100,
    R.string.station_200,
    R.string.station_365,
    R.string.station_730,
    R.string.station_1095,
    R.string.station_1825,
    R.string.station_3650,
)

private const val HEADER = 64
private const val LOWER = 0.1f
private const val STATION = 64
private const val NUMBER = 96
