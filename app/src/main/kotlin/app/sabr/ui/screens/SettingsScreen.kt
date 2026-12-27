package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.touch.Feelings
import app.sabr.core.touch.TouchStrength
import app.sabr.system.Language
import app.sabr.system.Languages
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
private fun protectionSummary(state: SabrUiState): String = when {
    !state.settings.hasBegun -> stringResource(R.string.protection_row_begin)
    state.isTampered -> stringResource(R.string.protection_row_needs_you)
    !state.settings.isOn -> stringResource(R.string.home_status_off)
    rememberNeedsUser(state) || state.health.pendingSteps.isNotEmpty() ->
        stringResource(R.string.protection_row_needs_you)
    else -> pluralStringResource(R.plurals.protection_days, state.dayNumber, state.dayNumber)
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
    }
    LanguageSection()
}

/** One tap, and Sabr speaks another language. Each stands there by its own name. */
@Composable
private fun LanguageSection() {
    val context = LocalContext.current
    val asOnPhone = stringResource(R.string.language_phone)
    RowGroup {
        SettingRow(stringResource(R.string.language_title), stringResource(R.string.language_detail))
        ChoicePills(
            options = listOf(null) + Language.entries,
            selected = remember { Languages.chosen(context) },
            label = { it?.ownName ?: asOnPhone },
            onSelect = { context.changeLanguage(it) },
            modifier = Modifier.testTag(TestTags.LANGUAGE),
        )
    }
}

/** From Android 13 on the phone builds the page anew by itself. */
internal fun Context.changeLanguage(language: Language?) {
    if (language == Languages.chosen(this)) return
    Languages.choose(this, language)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) findActivity()?.recreate()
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
