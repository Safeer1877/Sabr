package app.sabr.ui.reading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sabr.R
import app.sabr.content.ReaderLook
import app.sabr.core.quran.Quran
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.Sheet
import app.sabr.ui.design.TALL_SHEET
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.screens.Chevron
import app.sabr.ui.screens.SettingRow
import app.sabr.ui.screens.keepingMarks
import app.sabr.ui.screens.shareText

/** How the Qur'an is shown and heard: three things to choose, and the page behind changes at once. */
@Composable
fun BoxScope.ReaderLookSheet(
    isOpen: Boolean,
    look: ReaderLook,
    book: OpenBook,
    actions: ReaderActions,
    onClose: () -> Unit,
) = Sheet(isOpen, stringResource(R.string.reader_look), onClose) {
    Text(
        stringResource(R.string.reader_size),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = Spacing.lg),
    )
    Sizes(look.size) { size -> actions.onLook { copy(size = size) } }
    SettingRow(
        title = stringResource(R.string.reader_meaning),
        detail = book.credit ?: stringResource(R.string.translation_none),
        onClick = actions.onTranslations,
        trailing = { Chevron() },
    )
    SettingRow(
        title = stringResource(R.string.reader_voice),
        detail = look.reciter.let { if (isLatin()) it.latin else it.arabic },
        onClick = actions.onReciters,
        trailing = { Chevron() },
    )
    PrimaryButton(
        stringResource(R.string.after_off_done),
        onClose,
        Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
    )
}

@Composable
private fun Sizes(selected: Int, onSelect: (Int) -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    Row(
        modifier = Modifier
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colors.groove)
            .padding(4.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReaderLook.SIZES.forEachIndexed { index, _ ->
            val isSelected = index == selected
            val label = stringResource(R.string.reader_size_step, index + 1, ReaderLook.SIZES.size)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(if (isSelected) colors.ink else Color.Transparent)
                    .selectable(isSelected, role = Role.RadioButton) {
                        feedback()
                        onSelect(index)
                    }
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = label },
            ) {
                Text(
                    "\u0639",
                    fontSize = (SMALLEST_SAMPLE + index * SAMPLE_STEP).sp,
                    color = if (isSelected) colors.onInk else colors.ink,
                )
            }
        }
    }
}

/** Everything about one ayah: its meaning, the notes, what scholars say of it, and what can be done with it. */
@Composable
fun BoxScope.AyahSheet(
    book: OpenBook,
    ayah: Int,
    isKept: Boolean,
    onKeep: () -> Unit,
    onListen: () -> Unit,
    onClose: () -> Unit,
) {
    // The sheet still shows its ayah while it goes down.
    val shown = remember { intArrayOf(1) }
    if (ayah > 0) shown[0] = ayah
    val number = shown[0]
    val quran = book.quran
    val context = LocalContext.current
    val title = placeOf(quran, number)
    Sheet(ayah > 0, title, onClose, highest = TALL_SHEET) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconWord(Icons.Filled.PlayArrow, stringResource(R.string.listen_from_here), onListen)
            Row {
                KeepButton(isKept, onKeep)
                RoundButton(Icons.Filled.Share, stringResource(R.string.share), {
                    context.shareText(quran.shareable(number, book, title))
                })
            }
        }
        Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(quran.words(number).keepingMarks(), style = quranStyle(SHEET_SIZE), modifier = Modifier.fillMaxWidth())
            book.translation?.get(number)?.let { meaning ->
                Passage(null, withQuietNotes(meaning.text))
                if (meaning.notes.isNotEmpty()) {
                    Passage(
                        stringResource(R.string.ayah_notes),
                        AnnotatedString(meaning.notes),
                    )
                }
            }
            book.explanation?.get(
                number,
            )?.let { Passage(stringResource(R.string.ayah_explanation), AnnotatedString(it.text)) }
        }
    }
}

@Composable
private fun Passage(title: String?, text: AnnotatedString) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        title?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The ayah as it is sent to someone: whole, with its meaning, its place and whose translation it is. */
private fun Quran.shareable(ayah: Int, book: OpenBook, title: String): String = listOfNotNull(
    words(ayah),
    book.translation?.get(ayah)?.text,
    title + book.credit?.takeIf { book.translation != null }?.let { "\n$it" }.orEmpty(),
).joinToString("\n\n")

private const val SMALLEST_SAMPLE = 16
private const val SAMPLE_STEP = 5
private const val SHEET_SIZE = 28
