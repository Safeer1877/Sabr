package app.sabr.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.journey.DayPart
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Pattern
import app.sabr.core.journey.Trigger
import app.sabr.ui.Destination
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.fieldColors
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import java.time.ZoneId

/** Help for the heart: beads to count on, the way back after a slip, daily remembrance and the user's reason. */
@Composable
fun HeartScreen(
    journey: Journey,
    reflections: ReflectionLibrary,
    onNavigate: (Destination) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    PlacePage(scroll) {
        BeadSpace()
        val remembrances = reflections.remembrances
        val remembrance = remembrances[LocalWindowStage.current.beads.remembrance % remembrances.size]
        Text(
            remembrance.arabic,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Default),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg),
        )
        val hint = stringResource(R.string.heart_beads)
        Text(
            if (needsTransliteration()) "${remembrance.transliteration}\n$hint" else hint,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalWindowColors.current.inkSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        )
        RowGroup(Modifier.padding(top = Spacing.md)) {
            SettingRow(
                title = stringResource(R.string.tawbah_row),
                detail = stringResource(R.string.tawbah_row_detail),
                onClick = { onNavigate(Destination.TAWBAH) },
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.adhkar_title),
                detail = stringResource(R.string.adhkar_row),
                onClick = { onNavigate(Destination.ADHKAR) },
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.journey_title),
                detail = journey.summary(),
                onClick = { onNavigate(Destination.JOURNEY) },
                trailing = { Chevron() },
            )
        }
        Paragraph(stringResource(R.string.heart_intro), Modifier.padding(top = Spacing.md))
        HorizonSpace()
    }
}

/** The string of beads floats here. Each tap anywhere on it moves one bead along. */
@Composable
private fun BeadSpace() {
    val stage = LocalWindowStage.current
    val view = LocalView.current
    val count = stringResource(R.string.tasbih_count, stage.beads.count)
    StageSpace(
        fromTop = true,
        modifier = Modifier
            .clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.tasbih_tap),
                role = Role.Button,
            ) {
                stage.beads.next()
                stage.nudges++
                view.performHapticFeedback(
                    if (stage.beads.isRoundDone) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP,
                )
            }
            .semantics { contentDescription = count }
            .testTag(TestTags.BEADS),
    )
}

@Composable
private fun Journey.summary(): String = when {
    overcame > 0 -> pluralStringResource(R.plurals.journey_overcame, overcame, overcame)
    intention.isNotEmpty() -> intention
    else -> stringResource(R.string.journey_row_empty)
}

/** The user's own reason, what their notes show, and a way to erase it all. Slips are never counted here. */
@Composable
fun JourneyScreen(journey: Journey, onIntention: (String) -> Unit, onErase: () -> Unit, onBack: () -> Unit) {
    var intention by rememberSaveable(journey.intention) { mutableStateOf(journey.intention) }
    var confirmErase by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.journey_title), onBack)
        Paragraph(stringResource(R.string.journey_intro))
        TextField(
            value = intention,
            onValueChange = { intention = it.take(Journey.MAX_INTENTION) },
            label = { Text(stringResource(R.string.journey_intention)) },
            // The user may write in another language than the app speaks.
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
            minLines = 2,
            shape = MaterialTheme.shapes.medium,
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )
        PrimaryButton(
            text = stringResource(R.string.save),
            onClick = { onIntention(intention) },
            enabled = intention.trim() != journey.intention,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg),
        )
        if (journey.overcame > 0) {
            SectionTitle(stringResource(R.string.journey_wins_title))
            Paragraph(pluralStringResource(R.plurals.journey_overcame, journey.overcame, journey.overcame))
        }
        PatternSection(journey.pattern(ZoneId.systemDefault()))
        SectionTitle(stringResource(R.string.about_privacy))
        Paragraph(stringResource(R.string.journey_privacy))
        QuietButton(
            text = stringResource(if (confirmErase) R.string.journey_erase_confirm else R.string.journey_erase),
            onClick = {
                if (confirmErase) onErase()
                confirmErase = !confirmErase
            },
            color = LocalWindowColors.current.alarm,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
    }
}

@Composable
private fun PatternSection(pattern: Pattern) {
    if (pattern.dayPart == null && pattern.trigger == null) return
    SectionTitle(stringResource(R.string.journey_pattern_title))
    pattern.dayPart?.let { Paragraph(stringResource(R.string.journey_pattern_time, stringResource(it.label()))) }
    pattern.trigger?.let { Paragraph(stringResource(R.string.journey_pattern_trigger, stringResource(it.label()))) }
}

private fun DayPart.label(): Int = when (this) {
    DayPart.LATE_NIGHT -> R.string.part_late_night
    DayPart.MORNING -> R.string.part_morning
    DayPart.AFTERNOON -> R.string.part_afternoon
    DayPart.EVENING -> R.string.part_evening
}

fun Trigger.label(): Int = when (this) {
    Trigger.ALONE -> R.string.trigger_alone
    Trigger.TIRED -> R.string.trigger_tired
    Trigger.BORED -> R.string.trigger_bored
    Trigger.STRESSED -> R.string.trigger_stressed
    Trigger.SAD -> R.string.trigger_sad
    Trigger.SCROLLING -> R.string.trigger_scrolling
}
