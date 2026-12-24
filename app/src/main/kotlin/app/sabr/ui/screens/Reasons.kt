package app.sabr.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.core.guard.GuardSettings
import app.sabr.core.journey.Suggestion
import app.sabr.core.journey.Trigger
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoiceLines
import app.sabr.ui.design.SoftButton

/** What a press on the help does. Each of them keeps focus on. */
enum class HelpAction { TALK, REST_AT_NIGHT, HIDE_SHORT_VIDEOS, READ, BREATHE, WRITE, UNLOCK_SITE }

class ReasonHelp(@StringRes val text: Int, @StringRes val button: Int, val action: HelpAction)

/** What helps against [trigger]. What is already switched on is not offered again. */
fun helpFor(trigger: Trigger, guard: GuardSettings): ReasonHelp = when (trigger) {
    Trigger.ALONE -> ReasonHelp(R.string.help_alone, R.string.calm_message_friend, HelpAction.TALK)
    Trigger.TIRED -> if (guard.night == null) {
        ReasonHelp(R.string.help_tired, R.string.help_tired_do, HelpAction.REST_AT_NIGHT)
    } else {
        ReasonHelp(R.string.help_tired, R.string.help_breathe_do, HelpAction.BREATHE)
    }
    Trigger.BORED -> ReasonHelp(R.string.help_bored, R.string.help_read_do, HelpAction.READ)
    Trigger.STRESSED -> ReasonHelp(R.string.help_stressed, R.string.help_breathe_do, HelpAction.BREATHE)
    Trigger.SAD -> ReasonHelp(R.string.help_sad, R.string.help_write_do, HelpAction.WRITE)
    Trigger.SCROLLING -> if (guard.hideShortVideos) {
        ReasonHelp(R.string.help_scrolling, R.string.help_read_do, HelpAction.READ)
    } else {
        ReasonHelp(R.string.help_scrolling, R.string.help_scrolling_do, HelpAction.HIDE_SHORT_VIDEOS)
    }
    Trigger.NEEDS_SITE -> ReasonHelp(R.string.help_site, R.string.help_site_do, HelpAction.UNLOCK_SITE)
}

/** Asks what is going on, and answers with one thing that fits. The wait runs on while the user thinks. */
@Composable
fun WhatIsHappening(
    reason: Trigger?,
    guard: GuardSettings,
    onReason: (Trigger) -> Unit,
    onHelp: (HelpAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(TestTags.REASONS),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            stringResource(R.string.reason_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        ChoiceLines(Trigger.entries, reason, label = { stringResource(it.label()) }, onSelect = onReason)
        AnimatedContent(reason, label = "help") { shown ->
            if (shown == null) {
                Text(
                    stringResource(R.string.reason_private),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalWindowColors.current.inkSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                val help = helpFor(shown, guard)
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        stringResource(help.text),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SoftButton(stringResource(help.button), { onHelp(help.action) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

fun Trigger.label(): Int = when (this) {
    Trigger.ALONE -> R.string.trigger_alone
    Trigger.TIRED -> R.string.trigger_tired
    Trigger.BORED -> R.string.trigger_bored
    Trigger.STRESSED -> R.string.trigger_stressed
    Trigger.SAD -> R.string.trigger_sad
    Trigger.SCROLLING -> R.string.trigger_scrolling
    Trigger.NEEDS_SITE -> R.string.trigger_needs_site
}

/** One thing that would help, going by the user's own notes. */
@Composable
fun SuggestionNotice(suggestion: Suggestion, onAccept: () -> Unit) {
    val (text, button) = when (suggestion) {
        Suggestion.NIGHT_GUARD -> R.string.suggest_night to R.string.help_tired_do
        Suggestion.HIDE_SHORT_VIDEOS -> R.string.suggest_short_videos to R.string.help_scrolling_do
        Suggestion.ALLY -> R.string.suggest_ally to R.string.suggest_ally_do
        Suggestion.LONGER_WAIT -> R.string.suggest_longer to R.string.suggest_longer_do
    }
    Notice(stringResource(text), action = {
        SoftButton(stringResource(button), onAccept, Modifier.fillMaxWidth())
    })
}
