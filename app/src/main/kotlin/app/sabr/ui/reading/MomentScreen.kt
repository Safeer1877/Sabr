package app.sabr.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.feed.Card
import app.sabr.core.hadith.Hadith
import app.sabr.core.hadith.Hadiths
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.core.touch.Feelings
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.screens.ScreenHeader
import app.sabr.ui.screens.keepingMarks
import app.sabr.ui.screens.shareText
import app.sabr.ui.window.LocalWindowStage
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

class MomentActions(
    val onKeep: (SavedKind, Int) -> Unit = { _, _ -> },
    val onOpen: (Int) -> Unit = {},
    /** The card in view, to come back to. */
    val onCard: (Int) -> Unit = {},
    /** The last card was reached. */
    val onSeen: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** The few cards of today, to swipe through. After the last one it says that this is enough, and means it. */
@Composable
fun MomentScreen(
    place: FindPlace,
    hadiths: Hadiths,
    cards: List<Card>,
    practice: Practice,
    credit: String?,
    actions: MomentActions,
    startAt: Int = 0,
) {
    val pager = rememberPagerState(startAt) { cards.size + 1 }
    val scope = rememberCoroutineScope()
    val stage = LocalWindowStage.current
    val feel = rememberFeeling(Feelings.page)
    BackHandler(onBack = actions.onBack)
    LaunchedEffect(pager.settledPage) {
        actions.onCard(pager.settledPage)
        if (pager.settledPage > 0) {
            stage.nudges++
            feel()
        }
        if (pager.settledPage == cards.size) actions.onSeen()
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(stringResource(R.string.moment_title), actions.onBack)
        HorizontalPager(pager, Modifier.weight(1f).testTag(TestTags.MOMENT), key = { it }) { index ->
            CardSpace(pager, index) {
                when (val card = cards.getOrNull(index)) {
                    is Card.Ayah -> AyahCard(place, card.number, credit, practice, actions)
                    is Card.OfHadith -> hadiths[card.id]?.let { HadithCard(it, practice, actions) }
                    null -> Enough(actions.onBack)
                }
            }
        }
        Steps(pager, cards.size)
        QuietButton(
            stringResource(R.string.moment_next),
            { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            Modifier
                .align(Alignment.CenterHorizontally)
                .graphicsLayer { alpha = if (pager.currentPage < cards.size) 1f else 0f },
        )
    }
}

/** The words stand in the middle, larger when there are few. A card beside them waits smaller and faint. */
@Composable
private fun CardSpace(pager: PagerState, index: Int, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val away = (pager.currentPage + pager.currentPageOffsetFraction - index).absoluteValue.coerceAtMost(
                        1f,
                    )
                    alpha = 1f - away * FAR_FADE
                    scaleX = 1f - away * FAR_SHRINK
                    scaleY = scaleX
                }
                .fillMaxSize()
                .edgeFade(top = 14.dp, bottom = 22.dp)
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
            content = content,
        )
    }
}

@Composable
private fun AyahCard(place: FindPlace, ayah: Int, credit: String?, practice: Practice, actions: MomentActions) {
    val context = LocalContext.current
    val words = place.quran.words(ayah)
    val meaning = place.translation?.get(ayah)?.text
    val where = placeOf(place.quran, ayah)
    Text(
        words.keepingMarks(),
        style = quranStyle(if (words.length < SHORT) LARGE else USUAL).copy(textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth(),
    )
    meaning?.let { Said(withQuietNotes(it), MaterialTheme.typography.titleMedium) }
    Source(listOfNotNull(where, credit.takeIf { meaning != null }).joinToString("\n"))
    Row(verticalAlignment = Alignment.CenterVertically) {
        KeepButton(practice.isSaved(SavedKind.AYAH, ayah), { actions.onKeep(SavedKind.AYAH, ayah) })
        RoundButton(Icons.Filled.Share, stringResource(R.string.share), {
            context.shareText(
                listOfNotNull(words, meaning, where, credit.takeIf { meaning != null }).joinToString("\n\n"),
            )
        })
        QuietButton(stringResource(R.string.moment_open), { actions.onOpen(ayah) })
    }
}

@Composable
private fun HadithCard(hadith: Hadith, practice: Practice, actions: MomentActions) {
    Said(AnnotatedString(hadith.text), MaterialTheme.typography.titleLarge.forHadith())
    Source(sourceOf(hadith))
    Row(verticalAlignment = Alignment.CenterVertically) {
        KeepButton(practice.isSaved(SavedKind.HADITH, hadith.id), { actions.onKeep(SavedKind.HADITH, hadith.id) })
        ShareHadith(hadith)
    }
}

@Composable
private fun Enough(onBack: () -> Unit) {
    Said(AnnotatedString(stringResource(R.string.moment_enough)), MaterialTheme.typography.headlineSmall)
    Said(AnnotatedString(stringResource(R.string.moment_enough_detail)), MaterialTheme.typography.bodyLarge)
    PrimaryButton(stringResource(R.string.moment_done), onBack, Modifier.fillMaxWidth())
}

@Composable
private fun Said(text: AnnotatedString, style: TextStyle) = Text(
    text,
    style = style.copy(textDirection = TextDirection.Content),
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun Source(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = LocalWindowColors.current.inkSoft,
    textAlign = TextAlign.Center,
)

/** One small light for each card. They light up as the user goes along. */
@Composable
private fun Steps(pager: PagerState, count: Int) {
    val colors = LocalWindowColors.current
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val label = stringResource(R.string.moment_step, (pager.currentPage + 1).coerceAtMost(count), count)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxWidth(STEPS_WIDE)
                .height(14.dp)
                .clearAndSetSemantics { contentDescription = label },
        ) {
            val position = pager.currentPage + pager.currentPageOffsetFraction
            repeat(count) { index ->
                val lit = (position - index + 1f).coerceIn(0f, 1f)
                val along = size.width * (index + HALF) / count
                val x = if (isRightToLeft) size.width - along else along
                drawCircle(colors.light.copy(alpha = lit * HALO), 7.dp.toPx() * lit, Offset(x, center.y))
                drawCircle(colors.ink.copy(alpha = REST + (1f - REST) * lit), 2.5.dp.toPx(), Offset(x, center.y))
            }
        }
    }
}

private const val FAR_FADE = 0.75f
private const val FAR_SHRINK = 0.1f
private const val SHORT = 160
private const val LARGE = 34
private const val USUAL = 26
private const val STEPS_WIDE = 0.5f
private const val HALF = 0.5f
private const val HALO = 0.8f
private const val REST = 0.28f
