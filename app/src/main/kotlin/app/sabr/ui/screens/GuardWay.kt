package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sabr.R
import app.sabr.system.InstallSource
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.QuietButton
import app.sabr.ui.window.sculpted

/** One thing to do on the way to the guard's permission. */
enum class GuardStep {
    /** Android refuses once. Only then does it offer the choice of the next step. */
    TRY,

    /** "Allow restricted settings" on the App info page. */
    ALLOW,

    /** The switch itself. */
    SWITCH,
    ;

    /** Where to go on when the user comes back from the settings and the permission is still missing. */
    fun afterReturn(canRestrict: Boolean): GuardStep = when (this) {
        TRY -> ALLOW
        ALLOW -> SWITCH
        // It was refused after all, whatever Android said about how Sabr was installed.
        SWITCH -> if (canRestrict) ALLOW else SWITCH
    }

    companion object {
        fun first(needsTrust: Boolean): GuardStep = if (needsTrust) TRY else SWITCH
    }
}

/**
 * The way to the guard's permission, step by step. It goes on by itself whenever the user comes back
 * from Android's settings, so nobody has to remember what was next.
 */
@Stable
class GuardWay(
    private val context: Context,
    private val canRestrict: Boolean,
    step: GuardStep,
    isLong: Boolean,
) {
    var step by mutableStateOf(step)
        private set

    /** Whether all three steps are needed. Without the lock on restricted settings the switch is all there is. */
    var isLong by mutableStateOf(isLong)
        private set
    private var hasLeft = false

    val button: Int
        get() = when {
            step == GuardStep.ALLOW -> R.string.guard_setup_app_info
            step == GuardStep.SWITCH && isLong -> R.string.guard_way_open
            else -> R.string.guard_setup_agree
        }

    fun open() {
        hasLeft = true
        val details = appDetailsIntent(context)
        val accessibility = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        context.openFirstAvailable(if (step == GuardStep.ALLOW) listOf(details) else listOf(accessibility, details))
    }

    fun cameBack() {
        if (!hasLeft) return
        hasLeft = false
        show(step.afterReturn(canRestrict))
    }

    fun show(next: GuardStep) {
        if (next != GuardStep.SWITCH) isLong = true
        step = next
    }
}

@Composable
fun rememberGuardWay(): GuardWay {
    val context = LocalContext.current
    val way = rememberSaveable(
        saver = listSaver(
            save = { listOf(it.step.name, it.isLong) },
            restore = {
                GuardWay(context, InstallSource.canRestrict, GuardStep.valueOf(it[0] as String), it[1] as Boolean)
            },
        ),
    ) {
        val needsTrust = InstallSource.needsTrust(context)
        GuardWay(context, InstallSource.canRestrict, GuardStep.first(needsTrust), needsTrust)
    }
    LifecycleResumeEffect(way) {
        way.cameBack()
        onPauseOrDispose { }
    }
    return way
}

/** What to do now, with a picture of what will be seen, and what Sabr does with the permission. */
@Composable
fun GuardWaySteps(way: GuardWay) {
    AnimatedContent(way.step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "way") { step ->
        Column {
            if (way.isLong) {
                WayLights(step) { way.show(it) }
                Text(
                    stringResource(step.title()),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = Spacing.lg).semantics { heading() },
                )
            }
            PhoneSketch(step.sketch())
            Paragraph(stringResource(step.how()))
            if (way.isLong && step == GuardStep.ALLOW) {
                Elsewhere(R.string.guard_way_allow_missing) { way.show(GuardStep.TRY) }
            }
            if (InstallSource.canRestrict && step == GuardStep.SWITCH) {
                Elsewhere(R.string.guard_way_still_denied) { way.show(GuardStep.ALLOW) }
            }
        }
    }
}

@Composable
private fun Elsewhere(text: Int, onClick: () -> Unit) =
    QuietButton(stringResource(text), onClick, Modifier.padding(horizontal = Spacing.sm))

/** The three steps by their numbers. What is done stays lit, and each can be opened again. */
@Composable
private fun WayLights(now: GuardStep, onStep: (GuardStep) -> Unit) {
    val colors = LocalWindowColors.current
    Row(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
        GuardStep.entries.forEachIndexed { index, step ->
            val isDone = step <= now
            val label = stringResource(R.string.guard_way_step, index + 1, GuardStep.entries.size)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(step == now, role = Role.Tab) { onStep(step) }
                    .clearAndSetSemantics {
                        contentDescription = label
                        selected = step == now
                        onClick {
                            onStep(step)
                            true
                        }
                    }
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (isDone) colors.ink else colors.groove),
            ) {
                Text(
                    sculpted(index + 1),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isDone) colors.onInk else colors.inkSoft,
                )
            }
        }
    }
}

private fun GuardStep.title(): Int = when (this) {
    GuardStep.TRY -> R.string.guard_way_try_title
    GuardStep.ALLOW -> R.string.guard_way_allow_title
    GuardStep.SWITCH -> R.string.guard_way_switch_title
}

private fun GuardStep.how(): Int = when (this) {
    GuardStep.TRY -> R.string.guard_way_try
    GuardStep.ALLOW -> R.string.guard_way_allow
    GuardStep.SWITCH -> R.string.guard_setup_how
}

@Composable
private fun GuardStep.sketch(): Sketch {
    val apps = stringResource(R.string.sketch_installed_apps)
    val guard = stringResource(R.string.sketch_guard)
    return when (this) {
        GuardStep.TRY -> Sketch.Way(listOf(apps, guard), switch = null)
        GuardStep.ALLOW -> Sketch.Menu(stringResource(R.string.sketch_restricted))
        GuardStep.SWITCH -> Sketch.Way(listOf(apps), guard)
    }
}
