package app.sabr.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.cooldown.Cooldown
import app.sabr.core.protection.ProtectionSettings
import app.sabr.system.OemBackgroundGuide
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.ThemeMode
import app.sabr.ui.design.ChoicePills

/**
 * Everything that is not the streak and the switch: how strong protection is, the device's
 * problems, appearance and the promises Sabr makes. Kept off Home so Home stays calm.
 */
@Composable
fun SettingsScreen(
    state: SabrUiState,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onChange: (ProtectionSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val onBack = { onNavigate(Destination.HOME) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.settings_title), onBack)
        if (state.settings.isOn && state.health.pendingSteps.isNotEmpty()) {
            AlertCard(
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
        GlassGroup { StrengthSettings(state, onChange, onNavigate) }
        Paragraph(stringResource(R.string.strength_weakening_note))
        state.oemGuide?.let { DeviceGuide(it) }
        IconsSection()
        AppearanceSection(themeMode, onThemeMode)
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
    GroupDivider()
    SwitchRow(
        title = stringResource(R.string.strength_social),
        detail = stringResource(R.string.strength_social_detail),
        checked = settings.blockSocialApps,
        onCheckedChange = { onChange(settings.copy(blockSocialApps = it)) },
    )
    GroupDivider()
    SettingRow(
        title = stringResource(R.string.strength_cooldown),
        detail = stringResource(R.string.strength_cooldown_detail),
    )
    ChoicePills(
        options = Cooldown.ALLOWED_MINUTES.toList(),
        selected = settings.cooldownMinutes,
        label = { stringResource(R.string.strength_cooldown_minutes, it) },
        onSelect = { onChange(settings.copy(cooldownMinutes = it)) },
        modifier = Modifier.padding(bottom = Spacing.sm),
    )
    GroupDivider()
    SettingRow(
        title = stringResource(R.string.strength_hardened),
        detail = stringResource(
            if (settings.hardenedMode && state.isDeviceOwner) R.string.strength_hardened_on else R.string.strength_hardened_off,
        ),
        onClick = { onNavigate(Destination.HARDENED) },
        leading = { IconTile(Icons.Filled.Lock) },
        trailing = { Chevron() },
    )
    GroupDivider()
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
    GlassGroup {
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
    GlassGroup {
        SettingRow(
            title = stringResource(R.string.icons_key),
            detail = stringResource(R.string.icons_key_detail),
            leading = { IconTile(ImageVector.vectorResource(R.drawable.ic_key)) },
        )
        GroupDivider()
        SettingRow(
            title = stringResource(R.string.icons_sabr),
            detail = stringResource(R.string.icons_sabr_detail),
            onClick = { context.openFirstAvailable(listOf(statusNoticeIntent(context), appDetailsIntent(context))) },
            leading = { IconTile(ImageVector.vectorResource(R.drawable.ic_focus)) },
            trailing = { Chevron() },
        )
    }
}

@Composable
private fun AppearanceSection(themeMode: ThemeMode, onThemeMode: (ThemeMode) -> Unit) {
    SectionTitle(stringResource(R.string.appearance_title))
    GlassGroup {
        Text(
            text = stringResource(R.string.appearance_detail),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = Spacing.xs),
        )
        ChoicePills(
            options = ThemeMode.entries,
            selected = themeMode,
            label = { mode ->
                stringResource(
                    when (mode) {
                        ThemeMode.SYSTEM -> R.string.appearance_system
                        ThemeMode.LIGHT -> R.string.appearance_light
                        ThemeMode.DARK -> R.string.appearance_dark
                    },
                )
            },
            onSelect = onThemeMode,
            modifier = Modifier.padding(bottom = Spacing.sm),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val context = LocalContext.current
            GroupDivider()
            SettingRow(
                title = stringResource(R.string.language_title),
                detail = stringResource(R.string.language_detail),
                onClick = {
                    val page = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}".toUri())
                    runCatching { context.startActivity(page) }
                },
            )
        }
    }
}

@Composable
private fun AboutSection(onNavigate: (Destination) -> Unit) {
    val context = LocalContext.current
    val sourceUrl = stringResource(R.string.about_source_url)
    SectionTitle(stringResource(R.string.section_about))
    GlassGroup {
        SettingRow(
            title = stringResource(R.string.about_privacy),
            detail = stringResource(R.string.about_privacy_detail),
        )
        GroupDivider()
        SettingRow(
            title = stringResource(R.string.about_diagnostics),
            detail = stringResource(R.string.about_diagnostics_detail),
            onClick = { onNavigate(Destination.DIAGNOSTICS) },
            trailing = { Chevron() },
        )
        GroupDivider()
        SettingRow(
            title = stringResource(R.string.about_source),
            detail = stringResource(R.string.about_source_detail),
            onClick = { context.openFirstAvailable(listOf(Intent(Intent.ACTION_VIEW, sourceUrl.toUri()))) },
            trailing = { Chevron() },
        )
        GroupDivider()
        SettingRow(
            title = stringResource(R.string.credits_title),
            detail = stringResource(R.string.credits_detail),
            onClick = { onNavigate(Destination.CREDITS) },
            trailing = { Chevron() },
        )
    }
}
