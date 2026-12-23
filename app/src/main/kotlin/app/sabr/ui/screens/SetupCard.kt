package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.system.DeviceHealth
import app.sabr.system.Problem
import app.sabr.system.SetupStep
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.GlassButton
import app.sabr.ui.design.GlassSurface
import app.sabr.ui.design.PrimaryButton

/** The permission steps, shown once after the welcome and then only if one is still missing. */
@Composable
fun SetupScreen(health: DeviceHealth, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.setup_screen_title), onDone)
        SetupCard(health)
        PrimaryButton(
            text = stringResource(if (health.pendingSteps.isEmpty()) R.string.setup_continue else R.string.setup_later),
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.md),
        )
    }
}

@Composable
fun SetupCard(health: DeviceHealth) {
    val steps = health.pendingSteps
    val scheme = MaterialTheme.colorScheme
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .testTag(TestTags.SETUP_CARD),
        strong = steps.isNotEmpty(),
    ) {
        Column(
            modifier = Modifier
                .padding(Spacing.md)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (steps.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    IconTile(Icons.Filled.CheckCircle)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.setup_done_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.setup_done_detail),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Text(
                    text = pluralStringResource(R.plurals.setup_steps_left, steps.size, steps.size),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.setup_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                steps.forEachIndexed { index, step ->
                    SetupStepRow(number = index + 1, step = step, isNext = index == 0)
                }
            }
        }
    }
}

@Composable
private fun SetupStepRow(number: Int, step: SetupStep, isNext: Boolean) {
    val context = LocalContext.current
    val copy = step.copy()
    Column(
        modifier = Modifier.padding(top = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.setup_step_number, number),
            style = MaterialTheme.typography.labelLarge,
            color = if (isNext) LocalGlass.current.warning else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(copy.title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(copy.detail), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(copy.how),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val open = { context.openFirstAvailable(listOf(step.intent(context), appDetailsIntent(context))) }
        val buttonModifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs)
        GlassButton(stringResource(copy.action), onClick = { open() }, modifier = buttonModifier)
    }
}

@Composable
fun ProblemsSection(health: DeviceHealth) {
    if (health.problems.isEmpty()) return
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.section_problems))
    GlassGroup {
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
            if (index > 0) GroupDivider()
            SettingRow(
                title = title,
                detail = detail,
                onClick = { context.openFirstAvailable(listOf(problem.intent(), appDetailsIntent(context))) },
                leading = { IconTile(Icons.Filled.Warning, tint = LocalGlass.current.warning) },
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
        R.string.setup_open_settings,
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
