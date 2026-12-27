package app.sabr.ui.reading

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.Guide
import app.sabr.content.ReaderLook
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.core.quran.ReadingNews
import app.sabr.core.quran.Translation
import app.sabr.core.quran.WordPlace
import app.sabr.core.quran.wordEnds
import app.sabr.core.touch.Feelings
import app.sabr.recitation.Recitation
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.Sheet
import app.sabr.ui.design.rememberMotionEnabled
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.screens.Notice
import app.sabr.ui.screens.Paragraph
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The books the reader has open. Without a [translation] the Arabic flows as on a printed page. */
class OpenBook(
    val quran: Quran,
    val translation: Translation? = null,
    val isRightToLeft: Boolean = false,
    val credit: String? = null,
    val explanation: Translation? = null,
)

class ReaderActions(
    val onStopAt: (WordPlace) -> Unit = {},
    val onRead: (Int) -> Unit = {},
    val onForget: (Int) -> Unit = {},
    val onKeep: (Int) -> Unit = {},
    val onLook: (ReaderLook.() -> ReaderLook) -> Unit = {},
    val onTranslations: () -> Unit = {},
    val onReciters: () -> Unit = {},
    val onNewsSeen: () -> Unit = {},
    val recitation: RecitationActions = RecitationActions(),
    val onBack: () -> Unit = {},
)

/** What the reader has done so far, and the good news about it. */
class ReaderState(
    val light: ReadingLight,
    val practice: Practice,
    val look: ReaderLook,
    val recitation: Recitation,
    val news: ReadingNews? = null,
)

/**
 * The Qur'an, as one long page or in the pages of the mushaf of Madinah, which are turned from left to
 * right as a book in Arabic is. A light goes with the reader and is their bookmark.
 */
@Composable
fun ReaderScreen(book: OpenBook, state: ReaderState, actions: ReaderActions) {
    val quran = book.quran
    val light = state.light
    var opened by rememberSaveable { mutableIntStateOf(0) }
    var asked by rememberSaveable { mutableIntStateOf(0) }
    var isLookOpen by rememberSaveable { mutableStateOf(false) }
    val view = rememberOpenView(book, light, state.look.turnsPages)
    val isLit = state.look.guide != Guide.NONE && !isExploringByTouch()
    val guide = PageGuide(light, isLit) { opened = it }
    val pages = PagesRead(state.practice.pages, light::share) { asked = it }
    BackHandler(onBack = actions.onBack)
    KeepScreenOn()
    KeepPlace(view, light, isLit, actions)
    LightGoesOn(light, state.look)
    if (isLit && !state.recitation.isOpen) PageGoesWithLight(view, light)
    FollowRecitation(view, light, state.recitation)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            ReaderHeader(quran, view.page, actions.onBack) { isLookOpen = true }
            Box(Modifier.weight(1f).fillMaxWidth().testTag(TestTags.READER)) {
                view.Show { BookText(book, it, state.recitation.ayah, state.look.sizeSp, guide, pages) }
                ReaderNews(state.news, actions.onNewsSeen, Modifier.align(Alignment.TopCenter))
                if (isLit) BackToLight(view, light, Modifier.align(Alignment.BottomCenter))
            }
            if (isLit && !state.recitation.isOpen) {
                if (!state.look.knowsLight) LightHint(state.look.guide, light, actions)
                ThumbRail(light, goesByItself = state.look.guide == Guide.ITSELF)
            }
            ReaderFoot(state, view.page, pages, actions)
        }
        ReaderLookSheet(isLookOpen, state.look, book, actions) { isLookOpen = false }
        PageSheet(asked, asked in state.practice.pages, light, actions) { asked = 0 }
        AyahSheet(
            book = book,
            ayah = opened,
            isKept = state.practice.isSaved(SavedKind.AYAH, opened),
            onKeep = { actions.onKeep(opened) },
            onListen = {
                actions.recitation.onPlay(opened)
                opened = 0
            },
            onClose = { opened = 0 },
        )
    }
}

@Composable
private fun ReaderHeader(quran: Quran, page: Int, onBack: () -> Unit, onLook: () -> Unit) {
    val first = quran.ayahsOfPage(page).first
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        RoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack)
        Column(Modifier.weight(1f)) {
            Text(
                quran.sura(first).name(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.quran_page_part, page, quran.juz(first)),
                style = MaterialTheme.typography.labelMedium,
                color = LocalWindowColors.current.inkSoft,
            )
        }
        RoundButton(
            Icons.Filled.Settings,
            stringResource(R.string.reader_look),
            onLook,
            Modifier.testTag(TestTags.READER_LOOK),
        )
    }
}

/** Below the page: the voice, and how much of this page was read. */
@Composable
private fun ReaderFoot(
    state: ReaderState,
    page: Int,
    pages: PagesRead,
    actions: ReaderActions,
) {
    val light = state.light
    Column(Modifier.fillMaxWidth()) {
        if (state.recitation.isOpen) RecitationBar(state.recitation, actions.recitation)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!state.recitation.isOpen) {
                val listen = {
                    actions.recitation.onPlay(
                        light.place.ayah.takeIf {
                            light.quran.page(it) == page
                        } ?: light.quran.ayahsOfPage(page).first,
                    )
                }
                IconWord(Icons.Filled.PlayArrow, stringResource(R.string.listen_play), listen)
            }
            Spacer(Modifier.weight(1f))
            val share = if (page in pages.read) 1f else pages.share(page)
            PageLight(
                share = share,
                label = if (share >= 1f) {
                    stringResource(R.string.page_read)
                } else {
                    stringResource(R.string.page_share, (share * PERCENT).toInt())
                },
                onClick = { pages.onPage(page) },
                modifier = Modifier.testTag(TestTags.PAGE_READ),
            )
        }
    }
}

/** Told once, and gone as soon as the reader has done it. */
@Composable
private fun LightHint(guide: Guide, light: ReadingLight, actions: ReaderActions) {
    LaunchedEffect(light) {
        snapshotFlow { light.place }.drop(1).take(WORDS_TO_KNOW).collect {}
        actions.onLook { copy(knowsLight = true) }
    }
    // On ground of its own, or it would be read as the meaning of the ayah above it.
    Notice(
        stringResource(if (guide == Guide.ITSELF) R.string.light_hint_itself else R.string.light_hint),
        Modifier.padding(vertical = Spacing.sm),
    )
}

/** The reader looks at something elsewhere in the book, and the light still waits where they stopped. */
@Composable
private fun BackToLight(view: OpenView, light: ReadingLight, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    var isAway by remember { mutableStateOf(false) }
    LaunchedEffect(view, light) {
        snapshotFlow { view.heightOf(light.place)?.let { it in 0f..1f } != true }.collectLatest {
            // While the page moves on, the light may be out of sight for a moment.
            if (it) delay(REST_MILLIS)
            isAway = it
        }
    }
    AnimatedVisibility(isAway, modifier.padding(bottom = Spacing.sm), enter = fadeIn(), exit = fadeOut()) {
        val colors = LocalWindowColors.current
        val feedback = rememberTapFeedback()
        Text(
            stringResource(R.string.light_back),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onInk,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.ink)
                .clickable(role = Role.Button) {
                    feedback()
                    scope.launch { view.bring(light.place, READING_HEIGHT, isSmooth = false) }
                }
                .padding(horizontal = Spacing.lg, vertical = 14.dp),
        )
    }
}

/** A quiet word when the day's pages, a part or the whole Qur'an were read. It leaves by itself. */
@Composable
private fun ReaderNews(news: ReadingNews?, onSeen: () -> Unit, modifier: Modifier) {
    val touch = LocalTouch.current
    var shown by remember { mutableStateOf<ReadingNews?>(null) }
    if (news != null) shown = news
    LaunchedEffect(news) {
        if (news == null) return@LaunchedEffect
        touch.play(Feelings.milestone)
        delay(NEWS_MILLIS)
        onSeen()
    }
    AnimatedVisibility(news != null, modifier, enter = fadeIn() + slideInVertically(), exit = fadeOut()) {
        Notice(
            when (val now = shown) {
                null -> ""
                ReadingNews.GoalReached -> stringResource(R.string.news_goal)
                is ReadingNews.PartDone -> stringResource(R.string.news_part, now.juz)
                is ReadingNews.RoundDone -> stringResource(R.string.news_round)
            },
            onClick = onSeen,
        )
    }
}

/** A page that was read in another book can be lit by hand, and one that was not read well can be given back. */
@Composable
private fun BoxScope.PageSheet(
    page: Int,
    isRead: Boolean,
    light: ReadingLight,
    actions: ReaderActions,
    onClose: () -> Unit,
) {
    val shown = remember { intArrayOf(1) }
    // The sheet keeps saying the same while it goes down.
    val wasRead = remember { booleanArrayOf(false) }
    if (page > 0) {
        shown[0] = page
        wasRead[0] = isRead
    }
    Sheet(page > 0, stringResource(R.string.quran_page, shown[0]), onClose) {
        Paragraph(stringResource(if (wasRead[0]) R.string.page_forget_ask else R.string.page_mark_ask))
        PrimaryButton(
            stringResource(if (wasRead[0]) R.string.page_forget else R.string.page_mark),
            {
                if (wasRead[0]) {
                    light.forget(page)
                    actions.onForget(page)
                } else {
                    actions.onRead(page)
                }
                onClose()
            },
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
        )
        QuietButton(stringResource(R.string.page_leave), onClose, Modifier.align(Alignment.CenterHorizontally))
    }
}

/** Saves where the light is once it rests, and lets time and sight count for those who read without it. */
@Composable
private fun KeepPlace(view: OpenView, light: ReadingLight, isLit: Boolean, actions: ReaderActions) {
    val current by rememberUpdatedState(actions)
    LaunchedEffect(light, isLit) {
        if (!isLit) return@LaunchedEffect
        // Whoever only looks something up keeps their old place.
        snapshotFlow { light.place }.drop(1).collectLatest {
            delay(REST_MILLIS)
            current.onStopAt(it)
        }
    }
    LaunchedEffect(view, light, isLit) {
        if (isLit) return@LaunchedEffect
        val first = view.firstAyah
        while (true) {
            delay(WATCH_MILLIS)
            light.watch(view.page, WATCH_MILLIS, view.isEndInView(view.page))
            if (view.firstAyah != first) current.onStopAt(WordPlace(view.firstAyah))
        }
    }
    DisposableEffect(light, isLit) {
        val start = light.place
        onDispose {
            light.isRunning = false
            if (isLit && light.place != start) current.onStopAt(light.place)
        }
    }
}

/** The light that goes on by itself, word by word, as fast as the reader likes. */
@Composable
private fun LightGoesOn(light: ReadingLight, look: ReaderLook) {
    val touch = LocalTouch.current
    LaunchedEffect(look.guide) { light.isRunning = false }
    LaunchedEffect(light.isRunning, look.pace) {
        while (light.isRunning) {
            val next = light.next() ?: break
            val words = light.quran.words(next.ayah)
            val ends = wordEnds(words)
            val end = ends[next.read - 1]
            val start = ends.getOrNull(next.read - 2) ?: 0
            // The light lies on a word for as long as that word takes, then on the next.
            if (light.moveTo(next) == Step.PAGE) touch.play(Feelings.page)
            delay(look.pace.millisFor((start until end).count { words[it].isLetter() }, next.read == ends.size))
        }
        light.isRunning = false
    }
}

/** The lines rise by themselves, so that the one being read is always where the eye already is. */
@Composable
private fun PageGoesWithLight(view: OpenView, light: ReadingLight) {
    val moves = rememberMotionEnabled()
    LaunchedEffect(view, light, moves) {
        snapshotFlow { light.place }.drop(1).conflate().collect {
            // A finger that scrolls has the last word; the page goes on with the next step of the light.
            coroutineScope { launch { view.follow(light::place, moves) } }
        }
    }
}

/** The page and the light go with the recitation, unless the reader has gone elsewhere. */
@Composable
private fun FollowRecitation(view: OpenView, light: ReadingLight, recitation: Recitation) {
    val last = remember { intArrayOf(0) }
    LaunchedEffect(recitation.ayah, recitation.isOpen) {
        val before = last[0]
        last[0] = if (recitation.isOpen) recitation.ayah else 0
        if (!recitation.isOpen || recitation.ayah == 0) return@LaunchedEffect
        val quran = light.quran
        val wasFollowing = before == 0 || abs(view.page - quran.page(before)) <= 1
        if (before != 0 && recitation.ayah == before + 1 && wasFollowing) light.heard(before)
        if (wasFollowing) view.bring(WordPlace(recitation.ayah), READING_HEIGHT, isSmooth = true)
    }
}

/** Nobody should have to touch the screen again and again to keep reading. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** With TalkBack every ayah has to be a thing that can be found and opened, so the light stays away. */
@Composable
private fun isExploringByTouch(): Boolean {
    val context = LocalContext.current
    return remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
}

private const val PERCENT = 100
private const val WORDS_TO_KNOW = 5
private const val REST_MILLIS = 700L
private const val WATCH_MILLIS = 500L
private const val NEWS_MILLIS = 6_000L
