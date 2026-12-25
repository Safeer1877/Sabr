package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import app.sabr.R
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.protection.Beginning
import app.sabr.core.protection.Care
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.window.Subject
import app.sabr.guard.ScreenCapture
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.sculpted

private enum class Protect { WHAT, WAIT, TURN_ON }

/**
 * Whoever wants protection for the first time is led through it: what should stay away, how long turning it
 * off takes, and the one question Android asks. The other permissions follow, each with its own reason.
 */
@Composable
fun ProtectScreen(
    settings: ProtectionSettings,
    wasDeclined: Boolean,
    onTurnOn: (Beginning) -> Unit,
    onBack: () -> Unit,
    startAt: Int = 0,
) {
    var step by rememberSaveable { mutableIntStateOf(startAt) }
    // What a file from another phone brought along is there already.
    val brought = settings.guard.cares()
    var names by rememberSaveable { mutableStateOf(brought.map(Care::name)) }
    var minutes by rememberSaveable { mutableIntStateOf(settings.cooldownMinutes) }
    val cares = names.mapTo(LinkedHashSet(), Care::valueOf)
    val shown = Protect.entries[step]
    val back = { if (step == 0) onBack() else step-- }
    ShowInWindow(shown, minutes, cares)
    BackHandler { back() }
    AnimatedContent(shown, transitionSpec = { stepTransition() }, label = "protect") { now ->
        val place = now.ordinal
        val count = Protect.entries.size
        when (now) {
            Protect.WHAT -> StepPage(place, count, { back() }, R.string.setup_continue, { step++ }) {
                What(cares, brought) { names = it.map(Care::name) }
            }
            Protect.WAIT -> StepPage(place, count, { back() }, R.string.setup_continue, { step++ }) {
                StageSpace(above = stepTop(), share = WAIT_SHARE)
                StepHeading(R.string.welcome_wait, R.string.welcome_wait_detail)
                WaitChoice(minutes, Alignment.CenterHorizontally) { minutes = it }
            }
            Protect.TURN_ON -> StepPage(
                place,
                count,
                { back() },
                R.string.welcome_turn_on,
                { onTurnOn(Beginning(cares, minutes)) },
                TestTags.PROTECTION_TURN_ON,
            ) { TurnOn(wasDeclined) }
        }
    }
}

/** The arches light up with what is chosen, and the time of the wait can be seen while it is chosen. */
@Composable
private fun ShowInWindow(step: Protect, minutes: Int, cares: Set<Care>) {
    val stage = LocalWindowStage.current
    val digits = sculpted(minutes)
    val hasRoom = hasRoomForStage()
    SideEffect {
        stage.greetingLayers = arches(cares)
        stage.greeting = when (step) {
            Protect.WHAT -> if (hasRoom) Subject.Arches else Subject.Nothing
            Protect.WAIT -> Subject.Number(digits)
            // A page to read, with nothing in the window behind its words.
            Protect.TURN_ON -> Subject.Nothing
        }
    }
}

@Composable
private fun What(chosen: Set<Care>, brought: Set<Care>, onChange: (Set<Care>) -> Unit) {
    val stage = LocalWindowStage.current
    StageOverChoices(WHAT_HEIGHT)
    StepHeading(R.string.protect_title, R.string.protect_detail)
    Care.entries.filter { it != Care.PICTURES || ScreenCapture.isSupported }.forEach { care ->
        SwitchRow(
            title = stringResource(care.title()),
            detail = stringResource(care.detail()),
            checked = care in chosen,
            enabled = care !in brought,
            onCheckedChange = {
                if (it) stage.nudges++
                onChange(if (it) chosen + care else chosen - care)
            },
        )
    }
}

@Composable
private fun TurnOn(wasDeclined: Boolean) {
    Spacer(Modifier.height(Spacing.md))
    StepHeading(R.string.welcome_ready, R.string.welcome_ready_detail)
    PhoneSketch(Sketch.Question(stringResource(android.R.string.ok)))
    FactRow(ImageVector.vectorResource(R.drawable.ic_key), stringResource(R.string.welcome_key))
    FactRow(Icons.Filled.Info, stringResource(R.string.welcome_limits))
    FactRow(Icons.Filled.Favorite, stringResource(R.string.welcome_control))
    AnimatedVisibility(visible = wasDeclined, enter = fadeIn() + expandVertically()) {
        Notice(stringResource(R.string.onboarding_vpn_declined))
    }
}

private fun GuardSettings.cares(): Set<Care> = buildSet {
    if (shieldLevel != ShieldLevel.OFF && checkBrowsers) add(Care.PICTURES)
    if (hideShortVideos) add(Care.SCROLLING)
}

/** The websites are guarded in any case; the other arches light up as they later do on the page of protection. */
private fun arches(chosen: Set<Care>): List<Boolean> {
    val eyes = Care.PICTURES in chosen
    return listOfNotNull(true, eyes.takeIf { ScreenCapture.isSupported }, Care.SCROLLING in chosen, eyes, false, false)
}

private fun Care.title(): Int = when (this) {
    Care.PICTURES -> R.string.wish_pictures
    Care.SCROLLING -> R.string.wish_scrolling
}

private fun Care.detail(): Int = when (this) {
    Care.PICTURES -> R.string.wish_pictures_detail
    Care.SCROLLING -> R.string.wish_scrolling_detail
}

private const val WAIT_SHARE = 0.5f
private const val WHAT_HEIGHT = 460f
