package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.Dhikr
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SoftButton
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberTapFeedback

/** Morning and evening remembrances, one at a time. A tap below or on the words counts; the next one follows by itself. */
@Composable
fun AdhkarScreen(
    library: ReflectionLibrary,
    isMorningNow: Boolean,
    onDhikr: (String) -> Unit,
    onFinished: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var isMorning by rememberSaveable { mutableStateOf(isMorningNow) }
    var index by rememberSaveable(isMorning) { mutableIntStateOf(0) }
    var count by rememberSaveable(isMorning, index) { mutableIntStateOf(0) }
    val adhkar = library.adhkar.filter { if (isMorning) it.isForMorning else it.isForEvening }
    val feedback = rememberTapFeedback()
    val dhikr = adhkar.getOrNull(index)
    val onCount = {
        feedback()
        dhikr?.let(library::remembranceIn)?.let { onDhikr(it.key) }
        if (count + 1 >= (dhikr?.times ?: 0)) index += 1 else count += 1
        if (index == adhkar.size) onFinished(isMorning)
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(stringResource(R.string.adhkar_title), onBack)
        ChoicePills(
            options = listOf(true, false),
            selected = isMorning,
            label = { stringResource(if (it) R.string.adhkar_morning else R.string.adhkar_evening) },
            onSelect = { isMorning = it },
        )
        LinearProgressIndicator(
            progress = { index.toFloat() / adhkar.size },
            color = LocalWindowColors.current.ink,
            trackColor = LocalWindowColors.current.groove,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )
        if (dhikr == null) {
            Finished(Modifier.weight(1f))
            PrimaryButton(
                stringResource(R.string.after_off_done),
                onClick = onBack,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        } else {
            // Each one begins at its top, however far the one before it was scrolled.
            key(isMorning, index) {
                Column(Modifier.weight(1f).edgeFade().verticalScroll(rememberScrollState())) {
                    DhikrCard(dhikr, onCount)
                    Paragraph(
                        stringResource(R.string.adhkar_source, dhikr.source),
                        Modifier.padding(bottom = Spacing.xl),
                    )
                }
            }
            CountFoot(count, dhikr.times, onCount) { index += 1 }
        }
    }
}

/** A moment of rest in the middle of the page, before one goes on with the day. */
@Composable
private fun Finished(modifier: Modifier) = Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Text(
        stringResource(R.string.adhkar_complete),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
    )
}

/** Where the thumb is: a wide button that counts, and next to it the way past this one. */
@Composable
private fun CountFoot(count: Int, times: Int, onCount: () -> Unit, onSkip: () -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
) {
    SoftButton(stringResource(R.string.adhkar_skip), onSkip, Modifier.fillMaxHeight())
    PrimaryButton(
        stringResource(R.string.tasbih_tap) + "\n" + stringResource(R.string.adhkar_count, count, times),
        onCount,
        Modifier.weight(1f).heightIn(min = COUNT_HIGH.dp).testTag(TestTags.ADHKAR_COUNT),
    )
}

@Composable
private fun DhikrCard(dhikr: Dhikr, onCount: () -> Unit) {
    Column(
        modifier = Modifier
            .clickable(onClickLabel = stringResource(R.string.tasbih_tap), onClick = onCount)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = dhikr.arabic.keepingMarks(),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = FontFamily.Default,
                textDirection = TextDirection.Rtl,
                textAlign = TextAlign.Right,
                lineHeight = MaterialTheme.typography.headlineSmall.lineHeight * ARABIC_LINE_HEIGHT,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (needsTransliteration()) {
            Text(
                dhikr.transliteration,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalWindowColors.current.inkSoft,
            )
        }
        MeaningText(dhikr.meaning, MaterialTheme.typography.bodyLarge)
    }
}

private const val ARABIC_LINE_HEIGHT = 1.5f
private const val COUNT_HIGH = 88
