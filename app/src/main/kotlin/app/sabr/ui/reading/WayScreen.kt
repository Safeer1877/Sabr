package app.sabr.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.core.quran.Quran
import app.sabr.core.quran.QuranWay
import app.sabr.core.quran.WayPart
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.WindowColors
import app.sabr.ui.design.ChoiceLines
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.screens.Chevron
import app.sabr.ui.screens.Paragraph
import app.sabr.ui.screens.ScreenHeader
import app.sabr.ui.screens.SectionTitle
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop
import app.sabr.ui.window.stageShare
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class WayActions(
    /** Opens the reader at the first ayah of a page, or where the user stopped. */
    val onPage: (Int?) -> Unit = {},
    val onGoal: (Int) -> Unit = {},
    val onBack: () -> Unit = {},
)

@Composable
fun rememberWay(quran: Quran, practice: Practice): QuranWay =
    remember(quran, practice) { QuranWay(quran, practice, LocalDate.now().toEpochDay()) }

/** The way through the Qur'an in one row, for the place of the Qur'an: the lantern under way, and all thirty small. */
@Composable
fun WayGlimpse(way: QuranWay, onOpen: () -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    val now = way.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.way_open)) {
                feedback()
                onOpen()
            }
            .testTag(TestTags.QURAN_WAY)
            .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            Lantern(now.share, isCurrent = true, Modifier.size(56.dp, 78.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.quran_journey), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.way_part, now.juz) + "\n" + stringResource(R.string.way_pages, now.read, now.size),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.inkSoft,
                )
            }
            Chevron()
        }
        Canvas(Modifier.fillMaxWidth().height(14.dp).clearAndSetSemantics {}) {
            way.parts.forEachIndexed { index, part ->
                val x = size.width * (1f - (index + HALF) / way.parts.size)
                drawLeaf(Offset(x, center.y), Size(5.dp.toPx(), 9.dp.toPx()), part.share, colors)
            }
        }
    }
}

/**
 * The way through the Qur'an: thirty lanterns on a string of light, one for each part. A lantern fills as its
 * pages are read, and the string behind it begins to shine. Nothing here is ever taken away or compared.
 */
@Composable
fun WayScreen(quran: Quran, practice: Practice, actions: WayActions) {
    val way = rememberWay(quran, practice)
    var open by rememberSaveable { mutableIntStateOf(way.current.juz) }
    BackHandler(onBack = actions.onBack)
    val list = rememberLazyListState()
    NumberOfPages(practice.pages.size, list)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(stringResource(R.string.quran_journey), actions.onBack)
        LazyColumn(Modifier.fillMaxSize().edgeFade(bottom = 26.dp), list, PaddingValues(bottom = Spacing.xl)) {
            item { StageSpace(above = safeTop() + HEADER.dp, share = stageShare() - LOWER) }
            item { Today(way, practice.rounds, actions) }
            itemsIndexed(way.parts) { index, part ->
                Stop(quran, way, index, onOpen = { open = if (open == part.juz) 0 else part.juz })
                AnimatedVisibility(open == part.juz) { Leaves(part, practice.pages) { actions.onPage(it) } }
            }
        }
    }
}

/** The pages that were read float in the window as a number, and rise with the page when it is scrolled. */
@Composable
private fun NumberOfPages(pages: Int, list: LazyListState) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    SideEffect { stage.count = pages }
    DisposableEffect(stage) { onDispose { stage.count = null } }
    LaunchedEffect(stage, list, density) {
        snapshotFlow { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density else GONE }
            .collect { stage.pageScroll = it }
    }
}

/** What today asks for, the seven days behind it, and where this pace leads. */
@Composable
private fun Today(way: QuranWay, rounds: Int, actions: WayActions) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.way_pages, way.pagesRead, Quran.PAGES),
            style = type.headlineSmall,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        Paragraph(
            if (way.goal > 0) {
                stringResource(R.string.way_today, way.pagesToday, way.goal)
            } else {
                stringResource(R.string.way_today_free, way.pagesToday)
            },
        )
        Paragraph(
            if (way.partsDone == 0) {
                stringResource(R.string.way_empty)
            } else {
                stringResource(R.string.way_lit, way.partsDone, Quran.PARTS)
            },
        )
        if (rounds > 0) Paragraph(pluralStringResource(R.plurals.quran_rounds, rounds, rounds))
        WeekOfPages(way)
        PrimaryButton(
            stringResource(R.string.quran_continue),
            { actions.onPage(null) },
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
        )
        SectionTitle(stringResource(R.string.way_goal))
        ChoiceLines(
            options = QuranWay.GOALS,
            selected = way.goal,
            label = {
                if (it == 0) {
                    stringResource(
                        R.string.way_goal_none,
                    )
                } else {
                    pluralStringResource(R.plurals.way_goal_pages, it, it)
                }
            },
            onSelect = actions.onGoal,
            modifier = Modifier.padding(horizontal = Spacing.lg),
            alignment = Alignment.Start,
        )
        val until = way.daysLeft?.let {
            LocalDate.now().plusDays(it.toLong()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
        }
        Paragraph(until?.let { stringResource(R.string.way_until, it) } ?: stringResource(R.string.way_goal_detail))
    }
}

/** Seven leaves, as full as the day was. The user's own goal is a full leaf; without one, a page is. */
@Composable
private fun WeekOfPages(way: QuranWay) {
    val colors = LocalWindowColors.current
    val today = LocalDate.now()
    val full = way.goal.coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        way.week.forEachIndexed { index, pages ->
            val isToday = index == way.week.lastIndex
            val name = today.minusDays((way.week.lastIndex - index).toLong()).dayOfWeek
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(34.dp, 46.dp).clearAndSetSemantics {}) {
                    drawLeaf(center, Size(18.dp.toPx(), 26.dp.toPx()), pages.toFloat() / full, colors)
                }
                Text(
                    name.getDisplayName(DayStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.ExtraBold else null,
                    color = if (isToday) colors.ink else colors.inkSoft,
                )
            }
        }
    }
}

/** One lantern on the string, with its name on the side where there is room. */
@Composable
private fun Stop(quran: Quran, way: QuranWay, index: Int, onOpen: () -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    val part = way.parts[index]
    val isCurrent = part.juz == way.current.juz
    Box(
        Modifier
            .fillMaxWidth()
            .height(STOP.dp)
            .drawBehind { drawString(index, way, colors) }
            .clickable(role = Role.Button) {
                feedback()
                onOpen()
            },
    ) {
        val across = swing(index)
        Lantern(
            part.share,
            isCurrent,
            Modifier
                .align(BiasAbsoluteAlignment(across * 2 - 1, 1f))
                .size(LANTERN.dp, (LANTERN * TALL).dp),
        )
        val isLeft = across > HALF
        Column(
            Modifier
                .align(if (isLeft) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
                .fillMaxWidth(TEXT_WIDE)
                .padding(horizontal = Spacing.lg),
            horizontalAlignment = if (isLeft) AbsoluteAlignment.Left else AbsoluteAlignment.Right,
        ) {
            Text(
                stringResource(R.string.way_part, part.juz),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (isCurrent) FontWeight.ExtraBold else null,
            )
            Text(
                stringResource(R.string.way_from, placeOf(quran, quran.ayahsOfPage(part.pages.first).first)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSoft,
                textAlign = if (isLeft == (LocalLayoutDirection.current == LayoutDirection.Ltr)) TextAlign.Start else TextAlign.End,
            )
            if (part.read > 0) {
                Text(
                    stringResource(R.string.way_pages, part.read, part.size),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** The pages of one part, from right to left. A tap opens one. */
@Composable
private fun Leaves(part: WayPart, read: Set<Int>, onPage: (Int) -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.md)) {
            part.pages.chunked(IN_ROW).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { page ->
                        val label = stringResource(R.string.quran_page, page)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .clickable(role = Role.Button) {
                                    feedback()
                                    onPage(page)
                                }
                                .semantics { contentDescription = label },
                        ) {
                            val isRead = page in read
                            Canvas(Modifier.fillMaxSize()) {
                                drawLeaf(
                                    center,
                                    Size(30.dp.toPx(), 42.dp.toPx()),
                                    if (isRead) 1f else 0f,
                                    colors,
                                    glows = false,
                                )
                            }
                            Text(
                                "$page",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRead) colors.onInk else colors.ink,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                    }
                    repeat(IN_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The string from the foot of the lantern above to the ring of this one. Behind a finished part it shines. */
private fun DrawScope.drawString(index: Int, way: QuranWay, colors: WindowColors) {
    val ring = size.height - LANTERN.dp.toPx() * TALL + 2.dp.toPx()
    val room = size.width - LANTERN.dp.toPx()
    fun hangs(at: Int) = LANTERN.dp.toPx() * HALF + room * swing(at)
    val here = hangs(index)
    val above = if (index == 0) here else hangs(index - 1)
    val string = Path().apply {
        moveTo(above, 0f)
        cubicTo(above, ring * SAG, here, ring * (1 - SAG), here, ring)
    }
    val isLit = index > 0 && way.parts[index - 1].isDone
    val color = if (isLit) (if (colors.isDark) colors.light else colors.ink) else colors.ink.copy(alpha = STRING)
    drawPath(string, color, style = Stroke((if (isLit) SHINING else PLAIN).dp.toPx(), cap = StrokeCap.Round))
}

/** Where lantern [index] hangs, from the left edge at 0 to the right at 1: two on one side, two on the other. */
private fun swing(index: Int): Float = if (index / 2 % 2 == 0) RIGHT + LEAN * (index % 2) else LEFT - LEAN * (index % 2)

private typealias DayStyle = java.time.format.TextStyle

private const val HALF = 0.5f
private const val HEADER = 64
private const val LOWER = 0.1f
private const val GONE = 4_000f
private const val STOP = 158
private const val LANTERN = 76
private const val TALL = 1.4f
private const val TEXT_WIDE = 0.58f
private const val IN_ROW = 7
private const val STRING = 0.28f
private const val PLAIN = 2
private const val SHINING = 3
private const val SAG = 0.7f
private const val RIGHT = 0.78f
private const val LEFT = 0.22f
private const val LEAN = 0.1f
