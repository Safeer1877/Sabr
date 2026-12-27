package app.sabr.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.journey.Journey
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice
import app.sabr.ui.Destination
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SoftButton
import app.sabr.ui.today
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.stageShare

/**
 * Help for the heart: a hand in a hard moment, beads to count on, the way back after a slip, the adhkar,
 * and what is only the user's own, the diary and the years.
 */
@Composable
fun HeartScreen(
    journey: Journey,
    practice: Practice,
    reflections: ReflectionLibrary,
    onBead: () -> Unit,
    onNavigate: (Destination) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    val today = practice.on(today())
    PlacePage(scroll, foot = { Foot(onNavigate) }) {
        BeadSpace(practice.beads, onBead) { onNavigate(Destination.BEADS) }
        BeadWords(practice, reflections) { onNavigate(Destination.DHIKR) }
        RowGroup {
            SettingRow(
                title = stringResource(R.string.tawbah_row),
                detail = stringResource(R.string.tawbah_row_detail),
                onClick = { onNavigate(Destination.TAWBAH) },
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.adhkar_title),
                detail = stringResource(
                    when {
                        today.hadMorning && today.hadEvening -> R.string.adhkar_both_done
                        today.hadMorning -> R.string.adhkar_morning_done
                        today.hadEvening -> R.string.adhkar_evening_done
                        else -> R.string.adhkar_row
                    },
                ),
                onClick = { onNavigate(Destination.ADHKAR) },
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.diary_title),
                detail = journey.summary(),
                onClick = { onNavigate(Destination.JOURNEY) },
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.years_title),
                detail = stringResource(R.string.years_row_detail),
                onClick = { onNavigate(Destination.YEARS) },
                trailing = { Chevron() },
            )
        }
        Paragraph(stringResource(R.string.heart_intro), Modifier.padding(top = Spacing.md))
    }
}

/** What is reached for most, where the thumb is: the beads, and help, which nobody must have to look for. */
@Composable
private fun Foot(onNavigate: (Destination) -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier = Modifier.fillMaxWidth().height(
        IntrinsicSize.Min,
    ).padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
) {
    SoftButton(
        stringResource(R.string.beads_open),
        { onNavigate(Destination.BEADS) },
        Modifier.fillMaxHeight().testTag(TestTags.BEADS_OPEN),
    )
    PrimaryButton(
        stringResource(R.string.home_struggling),
        { onNavigate(Destination.CALM) },
        Modifier.weight(1f).fillMaxHeight(),
    )
}

/** What is being said, how much of it today, and the way to the record and the other remembrances. */
@Composable
private fun BeadWords(practice: Practice, reflections: ReflectionLibrary, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .testTag(TestTags.DHIKR_OPEN)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        SaidOnBeads(practice, reflections, stringResource(R.string.heart_beads))
        Text(
            stringResource(R.string.dhikr_open),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

/** The string of beads floats here. A tap counts the first one and opens the room where one goes on with a thumb. */
@Composable
private fun BeadSpace(place: BeadPlace, onBead: () -> Unit, onOpen: () -> Unit) {
    val top = placeTop()
    val count = stringResource(R.string.tasbih_count, place.count)
    val label = stringResource(R.string.tasbih_tap)
    val move = rememberNextBead(place, onBead)
    val open by rememberUpdatedState(onOpen)
    val isLarge = LocalDensity.current.fontScale >= LARGE_LETTERS
    StageSpace(
        above = top,
        // With large letters the beads give room, so that the words below them are in view.
        share = stageShare() - if (isLarge) LOWER else 0f,
        modifier = Modifier
            .pointerInput(move, top) {
                detectTapGestures { finger ->
                    move(Offset(finger.x / density, finger.y / density + top.value))
                    open()
                }
            }
            .semantics {
                contentDescription = count
                role = Role.Button
                onClick(label) {
                    move(Offset.Unspecified)
                    open()
                    true
                }
            }
            .testTag(TestTags.BEADS),
    )
}

@Composable
private fun Journey.summary(): String = when {
    entries.isNotEmpty() -> pluralStringResource(R.plurals.diary_pages, entries.size, entries.size)
    overcame > 0 -> pluralStringResource(R.plurals.journey_overcame, overcame, overcame)
    else -> stringResource(R.string.diary_row_empty)
}

private const val LARGE_LETTERS = 1.3f
private const val LOWER = 0.14f
