package app.sabr.ui.feed

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.feed.FeedCard
import app.sabr.core.feed.HadithTaste
import app.sabr.core.feed.Signal
import app.sabr.core.hadith.Hadith
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.prayer.label
import app.sabr.sound.Bed
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.reading.FindActions
import app.sabr.ui.reading.FindPlace
import app.sabr.ui.reading.HadithSheet
import app.sabr.ui.reading.RoundButton
import app.sabr.ui.reading.TopicName
import app.sabr.ui.reading.Waiting
import kotlinx.coroutines.flow.distinctUntilChanged

/** What the user has done with the hadiths so far, and what they hear while they read. */
class FeedState(val feed: Feed?, val needs: Set<String>, val taste: HadithTaste, val practice: Practice, val bed: Bed)

class FeedActions(
    val onSaw: (FeedCard) -> Unit = {},
    val onLearn: (FeedCard, Signal) -> Unit = { _, _ -> },
    val onLike: (FeedCard) -> Unit = {},
    val onKeep: (FeedCard) -> Unit = {},
    val onLess: (FeedCard) -> Unit = {},
    val onMore: () -> Unit = {},
    val onBed: (Bed) -> Unit = {},
    val onLearning: (Boolean) -> Unit = {},
    val onForget: () -> Unit = {},
    val onBack: () -> Unit = {},
)

private enum class FeedSheet { SOUND, LEARNED }

/**
 * The hadiths one below the other, each a card of its own. After some of them the feed rests and asks
 * whether to go on, because it is there to be taken into the day and not to hold anyone.
 */
@Composable
fun FeedScreen(place: FindPlace, state: FeedState, actions: FeedActions) {
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    val share = LocalShare.current
    val context = LocalContext.current
    var more by rememberSaveable { mutableStateOf<Int?>(null) }
    var sheet by rememberSaveable { mutableStateOf<FeedSheet?>(null) }
    val list = rememberLazyListState()
    val feed = state.feed
    val card = { id: Int? -> feed?.cards?.firstOrNull { it.id == id } }
    BackHandler(onBack = actions.onBack)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            FeedHeader(state, actions.onBack) { sheet = it }
            if (feed == null) {
                Waiting()
            } else {
                Watch(list, feed, actions)
                Cards(
                    list,
                    feed,
                    state,
                    actions,
                    onOpen = {
                        opened = it.id
                        actions.onLearn(it, Signal.OPENED)
                    },
                    onShare = { card ->
                        feed.hadiths[card.id]?.let { hadith ->
                            // The picture begins with the drawing that is on the card.
                            val look = PictureLook(feed.scenes[feed.cards.indexOf(card)], card.id)
                            val onShared = { actions.onLearn(card, Signal.SHARED) }
                            share.open(context.shareable(hadith, place.books, card.subject, look, onShared))
                        }
                    },
                    onMoreOf = { more = it.id },
                )
            }
        }
        HadithSheet(
            place,
            opened,
            FindActions(
                isKept = { state.practice.isSaved(SavedKind.HADITH, it.id) },
                onKeep = { hadith -> card(hadith.id)?.let(actions.onKeep) },
            ),
        ) { opened = null }
        CardMenu(card(more), feed, { actions.onLess(it) }) { more = null }
        BedSheet(sheet == FeedSheet.SOUND, state.bed, actions.onBed) { sheet = null }
        LearnedSheet(sheet == FeedSheet.LEARNED, state.taste, actions) { sheet = null }
    }
}

@Composable
private fun FeedHeader(state: FeedState, onBack: () -> Unit, onSheet: (FeedSheet) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
) {
    RoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack)
    val names = state.needs.mapNotNull(TopicName::of).map { stringResource(it.label) }
    Text(
        if (names.isEmpty()) {
            stringResource(
                R.string.feed_for_you,
            )
        } else {
            names.joinToString(stringResource(R.string.feed_comma))
        },
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics { heading() },
    )
    SignButton("sound", stringResource(R.string.bed_title), isLit = state.bed != Bed.NONE) { onSheet(FeedSheet.SOUND) }
    SignButton("tune", stringResource(R.string.feed_learned_title), isLit = false) { onSheet(FeedSheet.LEARNED) }
}

@Composable
private fun SignButton(sign: String, label: String, isLit: Boolean, onClick: () -> Unit) {
    val path = Signs.of(LocalContext.current)[sign] ?: return
    val feedback = rememberTapFeedback()
    val colors = LocalWindowColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                feedback()
                onClick()
            }
            .semantics { contentDescription = label },
    ) {
        Canvas(Modifier.size(24.dp)) {
            if (isLit) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(colors.light.copy(alpha = LIT), colors.light.copy(alpha = 0f)),
                        center,
                        size.width,
                    ),
                    size.width,
                )
            }
            drawSign(path, size.width, center, colors.ink)
        }
    }
}

@Composable
private fun Cards(
    list: LazyListState,
    feed: Feed,
    state: FeedState,
    actions: FeedActions,
    onOpen: (FeedCard) -> Unit,
    onShare: (FeedCard) -> Unit,
    onMoreOf: (FeedCard) -> Unit,
) {
    val looked by remember(list) { derivedStateOf { list.looked() } }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().testTag(TestTags.FEED),
        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        itemsIndexed(feed.cards, key = { _, card -> card.id }) { index, card ->
            val hadith = feed.hadiths[card.id] ?: return@itemsIndexed
            FeedCardView(
                words = wordsOf(card, hadith),
                scene = remember(card.id, feed.scenes[index]) { LivingScene(feed.scenes[index], card.id) },
                isLooked = looked == index,
                isLiked = card.id in state.taste.liked,
                isKept = state.practice.isSaved(SavedKind.HADITH, card.id),
                actions = CardActions(
                    onLike = { actions.onLike(card) },
                    onKeep = { actions.onKeep(card) },
                    onShare = { onShare(card) },
                    onOpen = { onOpen(card) },
                    onMore = { onMoreOf(card) },
                ),
            )
        }
        item(key = "rest") { Rest(feed, actions) }
    }
}

/** The end of this part. Taking one hadith along is worth more than reading twelve others. */
@Composable
private fun Rest(feed: Feed, actions: FeedActions) = Column(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = Spacing.lg, vertical = Spacing.xl)
        .testTag(TestTags.FEED_REST),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Spacing.md),
) {
    Text(
        stringResource(R.string.feed_rest),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        stringResource(R.string.feed_rest_detail),
        style = MaterialTheme.typography.bodyLarge,
        color = LocalWindowColors.current.inkSoft,
        textAlign = TextAlign.Center,
    )
    PrimaryButton(stringResource(R.string.moment_done), actions.onBack, Modifier.fillMaxWidth())
    if (feed.hasMore) QuietButton(stringResource(R.string.feed_more), actions.onMore)
}

/** The card that most of the eye is on. */
private fun LazyListState.looked(): Int = layoutInfo.run {
    val middle = (viewportStartOffset + viewportEndOffset) * EYE
    visibleItemsInfo.lastOrNull { it.offset <= middle }?.index ?: firstVisibleItemIndex
}

/** Notices what is read and what is passed by, so that the feed can learn from it. */
@Composable
private fun Watch(list: LazyListState, feed: Feed, actions: FeedActions) {
    val current by rememberUpdatedState(actions)
    val cards by rememberUpdatedState(feed.cards)
    LaunchedEffect(list) {
        var last: FeedCard? = null
        var since = 0L
        snapshotFlow { cards.getOrNull(list.looked()) }.distinctUntilChanged().collect { card ->
            val now = SystemClock.uptimeMillis()
            last?.let { before ->
                lookedFor(
                    before,
                    feed.hadiths[before.id],
                    now - since,
                )?.let { current.onLearn(before, it) }
            }
            last = card
            since = now
            card?.let { current.onSaw(it) }
        }
    }
}

/** What the time on a card says. In between it says nothing. */
fun lookedFor(card: FeedCard, hadith: Hadith?, millis: Long): Signal? {
    if (hadith == null || hadith.id != card.id) return null
    val needed = hadith.text.length * LETTER_MILLIS
    return when {
        millis > needed && millis < needed * ASLEEP + ASLEEP_MILLIS -> Signal.READ
        millis < PASSED_MILLIS -> Signal.PASSED
        else -> null
    }
}

private const val EYE = 0.45f
private const val LIT = 0.7f
private const val LETTER_MILLIS = 38L
private const val PASSED_MILLIS = 1_300L

/** The phone was put away with the card still open. */
private const val ASLEEP = 5
private const val ASLEEP_MILLIS = 60_000L
