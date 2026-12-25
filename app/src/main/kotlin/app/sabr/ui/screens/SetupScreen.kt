package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.window.Subject
import app.sabr.system.DeviceHealth
import app.sabr.system.Problem
import app.sabr.system.SetupStep
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.QuietButton
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.sculpted

/**
 * Leads through what Android still has to allow, one thing at a time: why it is needed, a picture of
 * what will be seen, and one button. Coming back with the permission given leads on by itself, and
 * nothing here has to be done now.
 */
@Composable
fun SetupScreen(health: DeviceHealth, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val names = rememberSaveable { health.pendingSteps.sorted().map(SetupStep::name) }
    val steps = names.map(SetupStep::valueOf)
    var skipped by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val step = steps.firstOrNull { it in health.pendingSteps && it.name !in skipped }
    AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "permission") { now ->
        val stage = LocalWindowStage.current
        LaunchedEffect(now == null) {
            stage.greeting = if (now == null) Subject.Number(sculpted(1)) else Subject.Nothing
            if (now == null) stage.spins++
        }
        if (now == null) {
            SetupEnd(isComplete = health.pendingSteps.isEmpty(), steps.size, onDone)
        } else {
            val way = rememberGuardWay()
            val ask = askFor(now)
            val isGuard = now == SetupStep.GUARD
            StepPage(
                place = steps.indexOf(now),
                count = steps.size,
                onBack = onDone,
                button = if (isGuard) way.button else now.copy().action,
                onNext = if (isGuard) way::open else ask,
                buttonTag = TestTags.SETUP_CARD,
                extra = {
                    QuietButton(
                        stringResource(R.string.setup_not_now),
                        { skipped = skipped + now.name },
                        Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
                    )
                },
            ) { PermissionStep(now, way) }
        }
    }
}

/** Android asks for some things in a small window and for others only on a page of its settings. */
@Composable
private fun askFor(step: SetupStep): () -> Unit {
    val context = LocalContext.current
    val notifications = rememberNotificationAccess()
    return {
        if (step == SetupStep.NOTIFICATIONS) {
            notifications.ask()
        } else {
            context.openFirstAvailable(listOf(step.intent(context), appDetailsIntent(context)))
        }
    }
}

@Composable
private fun PermissionStep(step: SetupStep, way: GuardWay) {
    val copy = step.copy()
    Spacer(Modifier.height(Spacing.lg))
    UnderStage(stringResource(copy.title), stringResource(copy.detail))
    Spacer(Modifier.height(Spacing.sm))
    if (step == SetupStep.GUARD) {
        GuardWaySteps(way)
        GuardFacts()
    } else {
        PhoneSketch(step.sketch())
        Paragraph(stringResource(copy.how))
    }
}

@Composable
private fun SetupStep.sketch(): Sketch = when (this) {
    SetupStep.NOTIFICATIONS, SetupStep.BATTERY -> Sketch.Question(stringResource(R.string.setup_allow))
    SetupStep.GUARD, SetupStep.ALWAYS_ON -> Sketch.Way(
        listOf(stringResource(R.string.app_name) + " ⚙"),
        stringResource(R.string.sketch_always_on),
    )
}

@Composable
private fun SetupEnd(isComplete: Boolean, count: Int, onDone: () -> Unit) =
    StepPage(count - 1, count, onBack = null, R.string.after_off_done, onDone) {
        StageSpace(above = stepTop(), share = END_SHARE)
        UnderStage(
            stringResource(if (isComplete) R.string.setup_done_title else R.string.setup_partly_title),
            stringResource(if (isComplete) R.string.setup_done_detail else R.string.setup_partly_detail),
        )
    }

@Composable
fun ProblemsSection(health: DeviceHealth) {
    if (health.problems.isEmpty()) return
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.section_problems))
    RowGroup {
        health.problems.forEachIndexed { index, problem ->
            val (title, detail) = when (problem) {
                Problem.LOCKDOWN -> stringResource(R.string.problem_lockdown_title) to stringResource(R.string.problem_lockdown_detail)
                Problem.PRIVATE_DNS -> stringResource(R.string.problem_private_dns_title) to
                    stringResource(R.string.problem_private_dns_detail)
                Problem.PROXY -> stringResource(R.string.problem_proxy_title) to stringResource(R.string.problem_proxy_detail)
                Problem.BYPASS_APPS -> stringResource(R.string.problem_bypass_apps_title) to
                    stringResource(R.string.problem_bypass_apps_detail, health.bypassApps.joinToString())
                Problem.SHIELD_FAILED -> stringResource(R.string.problem_shield_title) to stringResource(R.string.problem_shield_detail)
            }
            SettingRow(
                title = title,
                detail = detail,
                onClick = { context.openFirstAvailable(listOf(problem.intent(), appDetailsIntent(context))) },
                leading = { RowIcon(Icons.Filled.Warning) },
                trailing = {
                    Text(
                        stringResource(R.string.setup_open_settings),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
            )
        }
    }
}

private const val END_SHARE = 0.55f

private data class StepCopy(val title: Int, val detail: Int, val how: Int, val action: Int)

private fun SetupStep.copy(): StepCopy = when (this) {
    SetupStep.ALWAYS_ON -> StepCopy(
        R.string.setup_always_on_title,
        R.string.setup_always_on_detail,
        R.string.setup_always_on_how,
        R.string.setup_open_settings,
    )
    SetupStep.BATTERY -> StepCopy(
        R.string.setup_battery_title,
        R.string.setup_battery_detail,
        R.string.setup_battery_how,
        R.string.setup_allow,
    )
    SetupStep.NOTIFICATIONS -> StepCopy(
        R.string.setup_notifications_title,
        R.string.setup_notifications_detail,
        R.string.setup_notifications_how,
        R.string.setup_allow,
    )
    SetupStep.GUARD -> StepCopy(
        R.string.setup_guard_title,
        R.string.setup_guard_detail,
        R.string.guard_setup_how,
        R.string.guard_setup_agree,
    )
}

private fun SetupStep.intent(context: Context): Intent = when (this) {
    SetupStep.ALWAYS_ON -> Intent(Settings.ACTION_VPN_SETTINGS)
    SetupStep.BATTERY -> Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        "package:${context.packageName}".toUri(),
    )
    SetupStep.NOTIFICATIONS -> Intent(
        Settings.ACTION_APP_NOTIFICATION_SETTINGS,
    ).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    SetupStep.GUARD -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
}

private fun Problem.intent(): Intent = when (this) {
    Problem.LOCKDOWN -> Intent(Settings.ACTION_VPN_SETTINGS)
    Problem.PRIVATE_DNS -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
    Problem.PROXY -> Intent(Settings.ACTION_WIFI_SETTINGS)
    Problem.BYPASS_APPS -> Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
    Problem.SHIELD_FAILED -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
}
