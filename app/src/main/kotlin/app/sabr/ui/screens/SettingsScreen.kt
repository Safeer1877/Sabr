package app.sabr.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.touch.Feelings
import app.sabr.core.touch.TouchStrength
import app.sabr.system.OemBackgroundGuide
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.LocalTouch

/**
 * Everything that is not the streak and the switch: how strong protection is, the device's
 * problems, the look and the promises Sabr makes. Kept off Home so Home stays calm.
 */
@Composable
fun SettingsScreen(
    state: SabrUiState,
    onChange: (ProtectionSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
    onLook: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.settings_title), onBack)
        if (state.settings.isOn && state.health.pendingSteps.isNotEmpty()) {
            Notice(
                text = pluralStringResource(
                    R.plurals.setup_steps_left,
                    state.health.pendingSteps.size,
                    state.health.pendingSteps.size,
                ),
                onClick = { onNavigate(Destination.SETUP) },
            )
        }
        ProblemsSection(state.health)
        SectionTitle(stringResource(R.string.section_today))
        Paragraph(pluralStringResource(R.plurals.home_blocked_today, state.blockedToday, state.blockedToday))
        SectionTitle(stringResource(R.string.section_strength))
        RowGroup { StrengthSettings(state, onChange, onNavigate) }
        Paragraph(stringResource(R.string.strength_weakening_note))
        state.oemGuide?.let { DeviceGuide(it) }
        SectionTitle(stringResource(R.string.reminders_title))
        RowGroup {
            SettingRow(
                title = stringResource(R.string.reminders_row_off),
                detail = stringResource(R.string.reminders_intro),
                onClick = { onNavigate(Destination.REMINDERS) },
                trailing = { Chevron() },
            )
        }
        IconsSection()
        LookSection(onLook)
        TouchSection()
        SectionTitle(stringResource(R.string.move_title))
        RowGroup {
            SettingRow(
                title = stringResource(R.string.move_title),
                detail = stringResource(R.string.move_row_detail),
                onClick = { onNavigate(Destination.MOVE) },
                trailing = { Chevron() },
            )
        }
        AboutSection(onNavigate)
    }
}

@Composable
private fun StrengthSettings(
    state: SabrUiState,
    onChange: (ProtectionSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val settings = state.settings
    SwitchRow(
        title = stringResource(R.string.strength_family),
        detail = stringResource(R.string.strength_family_detail),
        checked = settings.useFamilyResolver,
        onCheckedChange = { onChange(settings.copy(useFamilyResolver = it)) },
    )
    SwitchRow(
        title = stringResource(R.string.strength_social),
        detail = stringResource(R.string.strength_social_detail),
        checked = settings.blockSocialApps,
        onCheckedChange = { onChange(settings.copy(blockSocialApps = it)) },
    )
    SettingRow(
        title = stringResource(R.string.strength_cooldown),
        detail = stringResource(R.string.strength_cooldown_detail),
    )
    WaitChoice(settings.cooldownMinutes) { onChange(settings.copy(cooldownMinutes = it)) }
    SettingRow(
        title = stringResource(R.string.strength_hardened),
        detail = stringResource(
            if (settings.hardenedMode && state.isDeviceOwner) R.string.strength_hardened_on else R.string.strength_hardened_off,
        ),
        onClick = { onNavigate(Destination.HARDENED) },
        trailing = { Chevron() },
    )
    AllowlistRow(settings.allowedHosts.size, onNavigate)
}

@Composable
private fun AllowlistRow(unlocked: Int, onNavigate: (Destination) -> Unit) {
    SettingRow(
        title = stringResource(R.string.strength_allowlist),
        detail = if (unlocked == 0) {
            stringResource(R.string.strength_allowlist_detail)
        } else {
            pluralStringResource(R.plurals.strength_allowlist_count, unlocked, unlocked)
        },
        onClick = { onNavigate(Destination.ALLOWLIST) },
        trailing = { Chevron() },
    )
}

@Composable
private fun DeviceGuide(guide: OemBackgroundGuide) {
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.section_device))
    RowGroup {
        SettingRow(
            title = stringResource(R.string.device_guide, guide.brand),
            detail = stringResource(R.string.device_guide_detail),
            onClick = {
                context.openFirstAvailable(
                    guide.screens.map { Intent().setComponent(it) } + appDetailsIntent(context),
                )
            },
            trailing = { Chevron() },
        )
    }
}

/** What the two small icons at the top of the phone are, and how to hide the one that can be hidden. */
@Composable
private fun IconsSection() {
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.section_icons))
    RowGroup {
        SettingRow(
            title = stringResource(R.string.icons_key),
            detail = stringResource(R.string.icons_key_detail),
            leading = { RowIcon(ImageVector.vectorResource(R.drawable.ic_key)) },
        )
        SettingRow(
            title = stringResource(R.string.icons_sabr),
            detail = stringResource(R.string.icons_sabr_detail),
            onClick = { context.openFirstAvailable(listOf(statusNoticeIntent(context), appDetailsIntent(context))) },
            leading = { RowIcon(ImageVector.vectorResource(R.drawable.ic_focus)) },
            trailing = { Chevron() },
        )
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
