package app.sabr.ui.reading

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReaderLook
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.core.quran.Translation
import app.sabr.recitation.Recitation
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags

/** The books the reader has open. Without a [translation] the Arabic flows as on a printed page. */
class OpenBook(
    val quran: Quran,
    val translation: Translation? = null,
    val isRightToLeft: Boolean = false,
    val credit: String? = null,
    val explanation: Translation? = null,
)

class ReaderActions(
    val onStopAt: (Int) -> Unit = {},
    val onRead: (Int) -> Unit = {},
    val onForget: (Int) -> Unit = {},
    val onKeep: (Int) -> Unit = {},
    val onLook: (ReaderLook.() -> ReaderLook) -> Unit = {},
    val onTranslations: () -> Unit = {},
    val onReciters: () -> Unit = {},
    val recitation: RecitationActions = RecitationActions(),
    val onBack: () -> Unit = {},
)

/**
 * The Qur'an, page by page as in the mushaf of Madinah, turned from left to right as a book in Arabic is.
 * A page counts as read when the reader has stayed with it and then turns it.
 */
@Composable
fun ReaderScreen(
    book: OpenBook,
    startAt: Int,
    practice: Practice,
    look: ReaderLook,
    recitation: Recitation,
    actions: ReaderActions,
) {
    val quran = book.quran
    val pager = rememberPagerState(quran.page(startAt) - 1) { Quran.PAGES }
    var opened by rememberSaveable { mutableIntStateOf(0) }
    var isLookOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = actions.onBack)
    KeepScreenOn()
    CountPages(pager, quran, startAt, actions)
    FollowRecitation(pager, quran, recitation)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            ReaderHeader(quran, pager.currentPage + 1, actions.onBack) { isLookOpen = true }
            HorizontalPager(
                pager,
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag(TestTags.READER),
                // The book opens on its right side, whichever way the rest of the app is read.
                reverseLayout = LocalLayoutDirection.current == LayoutDirection.Ltr,
                key = { it },
            ) { index ->
                ReaderPage(book, PagePlace(index + 1, startAt, recitation.ayah), look.sizeSp) { opened = it }
            }
            val page = pager.currentPage + 1
            ReaderFoot(
                recitation = recitation,
                isRead = page in practice.pages,
                onRead = { if (page in practice.pages) actions.onForget(page) else actions.onRead(page) },
                onListen = { actions.recitation.onPlay(quran.ayahsOfPage(page).first) },
                actions = actions.recitation,
            )
        }
        ReaderLookSheet(isLookOpen, look, book, actions) { isLookOpen = false }
        AyahSheet(
            book = book,
            ayah = opened,
            isKept = practice.isSaved(SavedKind.AYAH, opened),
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

/** Below the page: the voice, and the light that says that this page was read. */
@Composable
private fun ReaderFoot(
    recitation: Recitation,
    isRead: Boolean,
    onRead: () -> Unit,
    onListen: () -> Unit,
    actions: RecitationActions,
) {
    Column(Modifier.fillMaxWidth()) {
        if (recitation.isOpen) RecitationBar(recitation, actions)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (!recitation.isOpen) {
                IconWord(Icons.Filled.PlayArrow, stringResource(R.string.listen_play), onListen)
            }
            PageLight(isRead, onRead)
        }
    }
}

/** Marks a page as read when it is turned forward after long enough, and remembers where the reader is. */
@Composable
private fun CountPages(pager: PagerState, quran: Quran, startAt: Int, actions: ReaderActions) {
    LaunchedEffect(pager, quran) {
        var page = pager.settledPage
        var since = SystemClock.elapsedRealtime()
        actions.onStopAt(startAt)
        snapshotFlow { pager.settledPage }.collect { next ->
            if (next == page) return@collect
            val now = SystemClock.elapsedRealtime()
            if (next == page + 1 && now - since >= READING_MILLIS) actions.onRead(page + 1)
            page = next
            since = now
            actions.onStopAt(quran.ayahsOfPage(next + 1).first)
        }
    }
}

/** The page turns by itself when the recitation reaches the next one, unless the reader has gone elsewhere. */
@Composable
private fun FollowRecitation(pager: PagerState, quran: Quran, recitation: Recitation) {
    val last = remember { LastPage() }
    LaunchedEffect(recitation.ayah) {
        if (!recitation.isOpen) return@LaunchedEffect
        val page = quran.page(recitation.ayah) - 1
        val wasFollowing = last.value == 0 || pager.currentPage == last.value
        if (wasFollowing && pager.currentPage != page) pager.animateScrollToPage(page)
        last.value = page
    }
}

private class LastPage(var value: Int = 0)

/** Nobody should have to touch the screen again and again to keep reading. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private const val READING_MILLIS = 15_000L
