package app.sabr.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import app.sabr.R
import app.sabr.core.protection.ProtectionSettings
import app.sabr.system.OemBackgroundGuide
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState

/** How firm protection stands: the wait, more filters, what was unlocked, and what keeps it running. */
@Composable
fun StrengthScreen(
    state: SabrUiState,
    onChange: (ProtectionSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.section_strength), onBack)
        RowGroup { StrengthSettings(state, onChange, onNavigate) }
        Paragraph(stringResource(R.string.strength_weakening_note))
        state.oemGuide?.let { DeviceGuide(it) }
        IconsSection()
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

/** Some brands stop apps that run in the background, and keep the way out of it well hidden. */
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
