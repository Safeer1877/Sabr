package app.sabr.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.journey.Journey
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice
import app.sabr.core.touch.Feelings
import app.sabr.system.SetupStep
import app.sabr.ui.Destination
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.today
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.stageShare

class HeartState(val journey: Journey, val practice: Practice, val app: SabrUiState)

/**
 * Help for the heart, and everything that is the user's own: a hand in a hard moment, beads to count on,
 * the way back after a slip, the diary, and the guard and the settings.
 */
@Composable
fun HeartScreen(
    state: HeartState,
    reflections: ReflectionLibrary,
    onBead: () -> Unit,
    onNavigate: (Destination) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    val practice = state.practice
    val today = practice.on(today())
    PlacePage(scroll, foot = { HelpButton { onNavigate(Destination.CALM) } }) {
        BeadSpace(practice.beads, onBead)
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
                detail = state.journey.summary(),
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
        SectionTitle(stringResource(R.string.heart_own))
        OwnRows(state.app, onNavigate)
        Paragraph(stringResource(R.string.heart_intro), Modifier.padding(top = Spacing.md))
    }
}

/** Always in reach: whoever needs it must not have to look for it. */
@Composable
private fun HelpButton(onClick: () -> Unit) = PrimaryButton(
    text = stringResource(R.string.home_struggling),
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
)

/** The guard inside other apps and the settings, which belong to nobody but the user. */
@Composable
private fun OwnRows(app: SabrUiState, onNavigate: (Destination) -> Unit) {
    val layers = app.guardLayers()
    RowGroup {
        SettingRow(
            title = stringResource(R.string.heart_guard),
            detail = stringResource(
                if (SetupStep.GUARD in app.health.pendingSteps) {
                    R.string.guard_needs_permission
                } else {
                    R.string.guard_layers
                },
                layers.count { it },
                layers.size,
            ),
            onClick = { onNavigate(Destination.GUARD) },
            trailing = { Chevron() },
            modifier = Modifier.testTag(TestTags.GUARD_OPEN),
        )
        SettingRow(
            title = stringResource(R.string.heart_settings),
            detail = stringResource(R.string.heart_settings_detail),
            onClick = { onNavigate(Destination.SETTINGS) },
            trailing = { Chevron() },
            modifier = Modifier.testTag(TestTags.SETTINGS_OPEN),
        )
    }
}

/** What is being said, how much of it today, and the way to the record and the other remembrances. */
@Composable
private fun BeadWords(practice: Practice, reflections: ReflectionLibrary, onOpen: () -> Unit) {
    val remembrance = reflections.at(practice.beads)
    val today = practice.on(today())
    val soft = LocalWindowColors.current.inkSoft
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .testTag(TestTags.DHIKR_OPEN)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            remembrance.arabic,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Default),
            textAlign = TextAlign.Center,
        )
        if (needsTransliteration()) {
            Text(
                remembrance.transliteration,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
        val said = today.dhikr[remembrance.key] ?: 0
        Text(
            if (said == 0) {
                stringResource(R.string.heart_beads)
            } else {
                pluralStringResource(R.plurals.dhikr_today, said, said)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = soft,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.dhikr_open),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

/** The string of beads floats here. Each tap anywhere on it moves one bead along and lets it light up. */
@Composable
private fun BeadSpace(place: BeadPlace, onBead: () -> Unit) {
    val stage = LocalWindowStage.current
    val touch = LocalTouch.current
    val top = placeTop()
    val count = stringResource(R.string.tasbih_count, place.count)
    val label = stringResource(R.string.tasbih_tap)
    val now by rememberUpdatedState(place)
    val next by rememberUpdatedState(onBead)
    val move = {
        val after = now.next()
        val isLast = after.isRoundDone
        next()
        stage.nudges++
        touch.play(if (isLast) Feelings.roundDone else Feelings.bead(after.count, BeadPlace.ROUND))
        isLast
    }
    val isLarge = LocalDensity.current.fontScale >= LARGE_LETTERS
    StageSpace(
        above = top,
        // With large letters the beads give room, so that the words below them are in view.
        share = stageShare() - if (isLarge) LOWER else 0f,
        modifier = Modifier
            .pointerInput(stage, top) {
                detectTapGestures { finger ->
                    val isLast = move()
                    stage.drop(
                        finger.x / density,
                        finger.y / density + top.value,
                        if (isLast) ROUND_DROP else BEAD_DROP,
                    )
                }
            }
            .semantics {
                contentDescription = count
                role = Role.Button
                onClick(label) {
                    move()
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

private const val BEAD_DROP = 0.35f
private const val ROUND_DROP = 1.4f
private const val LARGE_LETTERS = 1.3f
private const val LOWER = 0.14f
