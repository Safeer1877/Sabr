package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import app.sabr.R
import app.sabr.core.journey.DayPart
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Pattern
import app.sabr.core.journey.Trigger
import app.sabr.ui.Destination
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.glassFieldColors
import java.time.ZoneId

/** Help for the heart: a hard moment, a slip, daily remembrance and the reason the user started. */
@Composable
fun HeartScreen(journey: Journey, onNavigate: (Destination) -> Unit) {
    ScreenColumn {
        TabTitle(stringResource(R.string.tab_heart), stringResource(R.string.heart_intro))
        GlassGroup {
            SettingRow(
                title = stringResource(R.string.home_struggling),
                detail = stringResource(R.string.heart_struggling_detail),
                onClick = { onNavigate(Destination.CALM) },
                leading = { IconTile(Icons.Filled.Favorite) },
                trailing = { Chevron() },
            )
            GroupDivider()
            SettingRow(
                title = stringResource(R.string.tawbah_row),
                detail = stringResource(R.string.tawbah_row_detail),
                onClick = { onNavigate(Destination.TAWBAH) },
                leading = { IconTile(Icons.Filled.Refresh) },
                trailing = { Chevron() },
            )
        }
        SectionTitle(stringResource(R.string.heart_section_daily))
        GlassGroup {
            SettingRow(
                title = stringResource(R.string.adhkar_title),
                detail = stringResource(R.string.adhkar_row),
                onClick = { onNavigate(Destination.ADHKAR) },
                leading = { IconTile(Icons.Filled.Star) },
                trailing = { Chevron() },
            )
        }
        SectionTitle(stringResource(R.string.heart_section_private))
        GlassGroup {
            SettingRow(
                title = stringResource(R.string.journey_title),
                detail = journey.summary(),
                onClick = { onNavigate(Destination.JOURNEY) },
                leading = { IconTile(if (journey.intention.isEmpty()) Icons.Filled.Edit else Icons.Filled.DateRange) },
                trailing = { Chevron() },
            )
        }
        TabBarSpace()
    }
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
        OutlinedTextField(
            value = intention,
            onValueChange = { intention = it.take(Journey.MAX_INTENTION) },
            label = { Text(stringResource(R.string.journey_intention)) },
            // The user may write in another language than the app speaks.
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
            minLines = 2,
            shape = MaterialTheme.shapes.medium,
            colors = glassFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        )
        PrimaryButton(
            text = stringResource(R.string.save),
            onClick = { onIntention(intention) },
            enabled = intention.trim() != journey.intention,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md),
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
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = Spacing.md),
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
