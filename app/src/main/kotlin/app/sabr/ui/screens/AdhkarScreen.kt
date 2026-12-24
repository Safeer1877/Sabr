package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import app.sabr.R
import app.sabr.content.Dhikr
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SoftButton
import app.sabr.ui.design.rememberTapFeedback
import java.time.LocalTime

/** Morning and evening remembrances, one at a time. Tap the card to count; the next one follows by itself. */
@Composable
fun AdhkarScreen(
    library: ReflectionLibrary,
    onDhikr: (String) -> Unit,
    onFinished: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var isMorning by rememberSaveable { mutableStateOf(LocalTime.now().hour in MORNING_HOURS) }
    var index by rememberSaveable(isMorning) { mutableIntStateOf(0) }
    var count by rememberSaveable(isMorning, index) { mutableIntStateOf(0) }
    val adhkar = library.adhkar.filter { if (isMorning) it.isForMorning else it.isForEvening }
    val feedback = rememberTapFeedback()
    BackHandler(onBack = onBack)
    ScreenColumn {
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
        val dhikr = adhkar.getOrNull(index)
        val wide = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
        if (dhikr == null) {
            Paragraph(stringResource(R.string.adhkar_complete))
            PrimaryButton(stringResource(R.string.after_off_done), onClick = onBack, modifier = wide)
            return@ScreenColumn
        }
        DhikrCard(dhikr, count) {
            feedback()
            library.remembranceIn(dhikr)?.let { onDhikr(it.key) }
            if (count + 1 >= dhikr.times) index += 1 else count += 1
            if (index == adhkar.size) onFinished(isMorning)
        }
        SoftButton(stringResource(R.string.adhkar_skip), onClick = { index += 1 }, modifier = wide)
        Paragraph(stringResource(R.string.adhkar_source, dhikr.source))
    }
}

@Composable
private fun DhikrCard(dhikr: Dhikr, count: Int, onCount: () -> Unit) {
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
        Text(
            stringResource(R.string.adhkar_count, count, dhikr.times),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val MORNING_HOURS = 0..12
private const val ARABIC_LINE_HEIGHT = 1.5f
