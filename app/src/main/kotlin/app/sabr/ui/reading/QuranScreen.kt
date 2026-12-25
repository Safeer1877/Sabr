package app.sabr.ui.reading

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.core.quran.Quran
import app.sabr.core.touch.Feelings
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.screens.Chevron
import app.sabr.ui.screens.PlacePage
import app.sabr.ui.screens.RowGroup
import app.sabr.ui.screens.SettingRow
import app.sabr.ui.screens.UnderStage
import app.sabr.ui.screens.placeTop
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace

class QuranActions(
    /** Opens the reader at an ayah, or where the user stopped. */
    val onRead: (Int?) -> Unit = {},
    val onFind: () -> Unit = {},
    val onKept: () -> Unit = {},
    val onWay: () -> Unit = {},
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
            val kept = practice.saved.count { it.kind == SavedKind.AYAH }
            SettingRow(
                title = stringResource(R.string.ayahs_kept_title),
                detail = if (kept == 0) {
                    stringResource(R.string.kept_none)
                } else {
                    pluralStringResource(R.plurals.kept_count, kept, kept)
                },
                onClick = actions.onKept,
                trailing = { Chevron() },
            )
        }
        if (quran != null) WayGlimpse(rememberWay(quran, practice), actions.onWay)
    }
}

/** The book floats here. A tap opens it. */
@Composable
private fun BookSpace(onOpen: () -> Unit) {
    val stage = LocalWindowStage.current
    val feedback = rememberFeeling(Feelings.page)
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

private const val OPEN_DROP = 0.8f
