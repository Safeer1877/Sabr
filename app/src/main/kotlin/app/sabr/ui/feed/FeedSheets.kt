package app.sabr.ui.feed

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.feed.FeedCard
import app.sabr.core.feed.HadithTaste
import app.sabr.prayer.label
import app.sabr.sound.Bed
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.Sheet
import app.sabr.ui.reading.ChoiceRow
import app.sabr.ui.reading.TopicName
import app.sabr.ui.screens.Paragraph
import app.sabr.ui.screens.SettingRow
import app.sabr.ui.screens.SwitchRow
import app.sabr.ui.screens.shareText

/** What else can be done with a card. */
@Composable
fun BoxScope.CardMenu(card: FeedCard?, feed: Feed?, onLess: (FeedCard) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf<FeedCard?>(null) }
    if (card != null) shown = card
    val hadith = shown?.let { feed?.hadiths?.get(it.id) }
    val topic = shown?.let { TopicName.of(it.subject) }?.let { stringResource(it.label) }.orEmpty()
    val credit = hadith?.let { stringResource(R.string.hadith_credit, it.id) }
    Sheet(card != null, topic, onClose) {
        SettingRow(
            stringResource(R.string.feed_less),
            stringResource(R.string.feed_less_detail),
            onClick = {
                shown?.let(onLess)
                onClose()
            },
        )
        SettingRow(
            stringResource(R.string.feed_share_text),
            stringResource(R.string.feed_share_text_detail),
            onClick = {
                hadith?.let { context.shareText("${it.text}\n\n${it.source}\n${it.grade}\n\n$credit") }
                onClose()
            },
        )
    }
}

/** What is heard while reading. Nothing, until the user wants something. */
@Composable
fun BoxScope.BedSheet(isOpen: Boolean, bed: Bed, onBed: (Bed) -> Unit, onClose: () -> Unit) =
    Sheet(isOpen, stringResource(R.string.bed_title), onClose, highest = TALL) {
        Paragraph(stringResource(R.string.bed_detail))
        Bed.entries.forEach { choice ->
            ChoiceRow(
                title = stringResource(choice.label),
                detail = choice.detail?.let { stringResource(it) }.orEmpty(),
                isSelected = choice == bed,
                onSelect = { onBed(choice) },
            )
        }
    }

/** Everything the feed knows about the user, in plain sight, with the way to take it back. */
@Composable
fun BoxScope.LearnedSheet(isOpen: Boolean, taste: HadithTaste, actions: FeedActions, onClose: () -> Unit) =
    Sheet(isOpen, stringResource(R.string.feed_learned_title), onClose, highest = TALL) {
        Paragraph(stringResource(R.string.feed_learned_detail))
        val dearest = taste.dearest.mapNotNull { key -> TopicName.of(key)?.let { it to taste.weights.getValue(key) } }
        if (dearest.isEmpty()) Paragraph(stringResource(R.string.feed_learned_nothing))
        dearest.take(MOST_SHOWN).forEach { (topic, weight) -> Liking(topic, weight / HadithTaste.STRONGEST) }
        SwitchRow(
            title = stringResource(R.string.feed_learning),
            detail = stringResource(R.string.feed_learning_detail),
            checked = taste.isLearning,
            onCheckedChange = actions.onLearning,
        )
        if (taste.weights.isNotEmpty() || taste.seen.isNotEmpty()) {
            QuietButton(
                stringResource(R.string.feed_forget),
                {
                    actions.onForget()
                    onClose()
                },
                Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }

@Composable
private fun Liking(topic: TopicName, share: Float) {
    val colors = LocalWindowColors.current
    val sign = Signs.of(LocalContext.current)[topic.key]
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Canvas(
            Modifier.size(24.dp).clearAndSetSemantics {},
        ) { sign?.let { drawSign(it, size.width, center, colors.ink) } }
        Text(stringResource(topic.label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Canvas(Modifier.size(96.dp, 8.dp).clearAndSetSemantics {}) {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(colors.groove, cornerRadius = round)
            val long = size.width * share.coerceIn(SHORTEST, 1f)
            val from = if (layoutDirection == LayoutDirection.Rtl) size.width - long else 0f
            drawRoundRect(colors.ink, Offset(from, 0f), size.copy(width = long), round)
        }
    }
}

private const val TALL = 0.86f
private const val MOST_SHOWN = 8
private const val SHORTEST = 0.12f
