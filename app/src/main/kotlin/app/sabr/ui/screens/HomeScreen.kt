package app.sabr.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.core.practice.Story
import app.sabr.core.touch.Feelings
import app.sabr.ui.Destination
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.today
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageAbove

class HomeActions(val onNavigate: (Destination) -> Unit = {}, val onStep: (StepOfNow) -> Unit = {})

/**
 * Home holds only what matters in the moment: the days, floating in the window; the words of today; and the
 * one good thing that fits now. What Sabr guards the user from is nobody's business, so Home does not say
 * it. When something about it [needsUser], one line leads there.
 */
@Composable
fun HomeScreen(
    practice: Practice,
    actions: HomeActions,
    needsUser: Boolean = false,
    words: WordsOfToday? = null,
    step: StepOfNow = StepOfNow(),
    scroll: ScrollState = rememberScrollState(),
) {
    BoxWithConstraints(Modifier.fillMaxSize().aboveHorizon()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .edgeFade(top = PLACE_FADE_TOP.dp, bottom = Spacing.sm)
                .verticalScroll(scroll),
        ) {
            StageAbove(
                available = this@BoxWithConstraints.maxHeight,
                above = placeTop(),
                modifier = Modifier.spinOnTap(placeTop()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    DaysText(practice) { actions.onNavigate(Destination.YEARS) }
                    if (needsUser) {
                        Notice(
                            stringResource(R.string.home_needs_you),
                            onClick = { actions.onNavigate(Destination.GUARD) },
                        )
                    }
                }
                Column(Modifier.padding(bottom = Spacing.md)) {
                    // What needs the user comes first, and the words wait behind the button.
                    MomentOfToday(practice, words.takeUnless { needsUser }) { actions.onNavigate(Destination.MOMENT) }
                    StepButton(step, practice.on(today()).hadMoment) { actions.onStep(step) }
                }
            }
        }
    }
}

/** A tap on the number spins it and sends a ring over the glass, only because it is lovely to touch. */
@Composable
private fun Modifier.spinOnTap(top: Dp): Modifier {
    val stage = LocalWindowStage.current
    val feedback = rememberFeeling(Feelings.drop(TAP_WEIGHT))
    return pointerInput(stage, top) {
        detectTapGestures { place ->
            feedback()
            stage.spins++
            stage.drop(place.x / density, place.y / density + top.value, TAP_WEIGHT)
        }
    }
}

/** The days with Sabr, which nothing takes away, and below them the days in a row and the next station. */
@Composable
private fun DaysText(practice: Practice, onOpen: () -> Unit) {
    val feedback = rememberTapFeedback()
    val open = {
        feedback()
        onOpen()
    }
    val label = stringResource(R.string.years_open)
    val story = remember(practice) { Story(practice, today()) }
    val days = story.daysCame.coerceAtLeast(1)
    val title = pluralStringResource(R.plurals.years_picture, days)
    val detail = daysDetail(story, days, practice.visitsInARow(today()))
    UnderStage(
        title,
        detail,
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = open)
            .clearAndSetSemantics {
                testTag = TestTags.HOME_DAYS
                contentDescription = "$days $title. $detail"
                role = Role.Button
                onClick(label) {
                    open()
                    true
                }
            },
    )
}

@Composable
private fun daysDetail(story: Story, days: Int, inARow: Int): String {
    val next = story.next
    val way = when {
        days > 1 && days in Story.STATIONS -> stringResource(R.string.home_milestone_reached, days)
        next == null -> ""
        else -> pluralStringResource(R.plurals.home_milestone_left, next - days, next - days, next)
    }
    // One day is not a row yet.
    if (inARow < 2) return way
    return stringResource(
        R.string.home_days_detail,
        pluralStringResource(R.plurals.visits_in_a_row, inARow, inARow),
        way,
    ).trim()
}

private const val TAP_WEIGHT = 0.55f
