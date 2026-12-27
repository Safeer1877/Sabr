package app.sabr.ui.reading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.sabr.R
import app.sabr.core.hadith.Hadith
import app.sabr.core.hadith.HadithLesson
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.Sheet
import app.sabr.ui.design.TALL_SHEET
import app.sabr.ui.feed.LocalShare
import app.sabr.ui.feed.Shareable
import app.sabr.ui.feed.shareable
import app.sabr.ui.screens.Chevron
import app.sabr.ui.screens.SettingRow
import app.sabr.ui.screens.shareText

/** One hadith, whole: its words, where it stands, how sound it is, and what the scholars take from it. */
@Composable
fun BoxScope.HadithSheet(place: FindPlace, id: Int?, actions: FindActions, onClose: () -> Unit) {
    // It keeps showing the same hadith while it goes down.
    var shown by remember { mutableStateOf<Hadith?>(null) }
    val opened by produceState<Hadith?>(null, id, place.language) {
        value = id?.let { place.books.hadiths(place.language)[it] }
        if (value != null) shown = value
    }
    val lesson by produceState<HadithLesson?>(null, shown?.id, place.language) {
        value = shown?.let { place.books.lesson(place.language, it.id) }
    }
    val hadith = shown
    Sheet(id != null && opened != null, stringResource(R.string.hadith_name), onClose, highest = TALL_SHEET) {
        if (hadith == null) return@Sheet
        Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(hadith.text, style = MaterialTheme.typography.titleMedium.forHadith())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sourceOf(hadith),
                    style = MaterialTheme.typography.labelLarge,
                    color = LocalWindowColors.current.inkSoft,
                    modifier = Modifier.weight(1f),
                )
                KeepButton(actions.isKept(hadith), { actions.onKeep(hadith) })
                ShareHadith(hadith, place)
            }
        }
        TalkRow("${hadith.text}\n\n${sourceOf(hadith)}")
        Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            lesson?.let { Lesson(it) }
            Text(
                stringResource(R.string.hadith_credit, hadith.id),
                style = MaterialTheme.typography.labelMedium,
                color = LocalWindowColors.current.inkSoft,
            )
        }
    }
}

@Composable
fun ShareHadith(hadith: Hadith, place: FindPlace) {
    val context = LocalContext.current
    ShareRound { context.shareable(hadith, place.books) }
}

/** Shows the picture first. Everything that can be shared goes this way. */
@Composable
fun ShareRound(what: () -> Shareable) {
    val share = LocalShare.current
    RoundButton(
        Icons.Filled.Share,
        stringResource(R.string.share),
        { share.open(what()) },
        Modifier.testTag(TestTags.SHARE),
    )
}

/** Begins a talk in the group people already have, about the very words, with their source beside them. */
@Composable
fun TalkRow(words: String) {
    val context = LocalContext.current
    val questions = stringResource(R.string.talk_questions)
    SettingRow(
        title = stringResource(R.string.talk_title),
        detail = stringResource(R.string.talk_detail),
        onClick = { context.shareText("$words\n\n$questions") },
        trailing = { Chevron() },
    )
}

@Composable
private fun Lesson(lesson: HadithLesson) {
    Heading(stringResource(R.string.hadith_explained))
    Text(lesson.explanation, style = MaterialTheme.typography.bodyLarge)
    if (lesson.points.isNotEmpty()) {
        Heading(stringResource(R.string.hadith_teaches))
        lesson.points.forEach { point ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("\u2022", style = MaterialTheme.typography.bodyLarge)
                Text(point, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
