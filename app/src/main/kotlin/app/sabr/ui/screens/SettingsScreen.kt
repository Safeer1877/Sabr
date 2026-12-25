package app.sabr.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.touch.Feelings
import app.sabr.core.touch.TouchStrength
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.LocalTouch

/** Everything that is set once and then left alone: protection, reminders, the look, and what Sabr promises. */
@Composable
fun SettingsScreen(state: SabrUiState, onNavigate: (Destination) -> Unit, onLook: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.settings_title), onBack)
        RowGroup {
            SettingRow(
                title = stringResource(R.string.protection_title),
                detail = protectionSummary(state),
                onClick = { onNavigate(Destination.GUARD) },
                trailing = { Chevron() },
                modifier = Modifier.testTag(TestTags.PROTECTION_OPEN),
            )
            SettingRow(
                title = stringResource(R.string.reminders_title),
                detail = stringResource(R.string.reminders_intro),
                onClick = { onNavigate(Destination.REMINDERS) },
                trailing = { Chevron() },
                modifier = Modifier.testTag(TestTags.REMINDERS_OPEN),
            )
        }
        LookSection(onLook)
        TouchSection()
        AboutSection(onNavigate)
    }
}

/** How protection is doing, in one line. */
@Composable
private fun protectionSummary(state: SabrUiState): String {
    val layers = state.guardLayers()
    return when {
        !state.settings.hasBegun -> stringResource(R.string.protection_row_begin)
        state.isTampered -> stringResource(R.string.protection_row_needs_you)
        !state.settings.isOn -> stringResource(R.string.home_status_off)
        rememberNeedsUser(state) || state.health.pendingSteps.isNotEmpty() ->
            stringResource(R.string.protection_row_needs_you)
        else -> stringResource(R.string.guard_layers, layers.count { it }, layers.size)
    }
}

@Composable
private fun LookSection(onLook: () -> Unit) {
    SectionTitle(stringResource(R.string.look))
    RowGroup {
        SettingRow(
            title = stringResource(R.string.look_title),
            detail = stringResource(R.string.look_detail),
            onClick = onLook,
            modifier = Modifier.testTag(TestTags.LOOK_OPEN),
            trailing = { Chevron() },
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val context = LocalContext.current
            SettingRow(
                title = stringResource(R.string.language_title),
                detail = stringResource(R.string.language_detail),
                onClick = {
                    val page = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}".toUri())
                    runCatching { context.startActivity(page) }
                },
                trailing = { Chevron() },
            )
        }
    }
}

/** How strongly the phone answers the finger. Each choice can be felt at once. */
@Composable
private fun TouchSection() {
    val touch = LocalTouch.current
    if (!touch.isThere) return
    RowGroup {
        SettingRow(stringResource(R.string.touch_title), stringResource(R.string.touch_detail))
        ChoicePills(TouchStrength.entries, touch.strength, { stringResource(it.label()) }, {
            touch.choose(it)
            touch.play(Feelings.kept)
        })
    }
}

private fun TouchStrength.label(): Int = when (this) {
    TouchStrength.OFF -> R.string.touch_off
    TouchStrength.GENTLE -> R.string.touch_gentle
    TouchStrength.FULL -> R.string.touch_full
}

@Composable
private fun AboutSection(onNavigate: (Destination) -> Unit) {
    val context = LocalContext.current
    val sourceUrl = stringResource(R.string.about_source_url)
    SectionTitle(stringResource(R.string.section_about))
    RowGroup {
        SettingRow(
            title = stringResource(R.string.move_title),
            detail = stringResource(R.string.move_row_detail),
            onClick = { onNavigate(Destination.MOVE) },
            trailing = { Chevron() },
        )
        SettingRow(
            title = stringResource(R.string.about_privacy),
            detail = stringResource(R.string.about_privacy_detail),
        )
        SettingRow(
            title = stringResource(R.string.about_diagnostics),
            detail = stringResource(R.string.about_diagnostics_detail),
            onClick = { onNavigate(Destination.DIAGNOSTICS) },
            trailing = { Chevron() },
        )
        SettingRow(
            title = stringResource(R.string.about_source),
            detail = stringResource(R.string.about_source_detail),
            onClick = { context.openFirstAvailable(listOf(Intent(Intent.ACTION_VIEW, sourceUrl.toUri()))) },
            trailing = { Chevron() },
        )
        SettingRow(
            title = stringResource(R.string.credits_title),
            detail = stringResource(R.string.credits_detail),
            onClick = { onNavigate(Destination.CREDITS) },
            trailing = { Chevron() },
        )
    }
}
