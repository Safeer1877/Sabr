package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.cooldown.Cooldown
import app.sabr.core.protection.ProtectionSettings
import app.sabr.system.OemBackgroundGuide
import app.sabr.ui.Destination
import app.sabr.ui.LocalGlass
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.ThemeMode
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.GlassButton
import app.sabr.ui.design.GlassOrb
import app.sabr.ui.design.GlassSurface
import app.sabr.ui.design.PrimaryButton
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    state: SabrUiState,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onTurnOn: () -> Unit,
    onRestart: () -> Unit,
    onChange: (ProtectionSettings) -> Unit,
    onTurnOff: () -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    ScreenColumn {
        StatusHero(state, onTurnOn, onRestart)
        if (state.settings.isOn) SetupCard(state.health)
        StrugglingCard(onClick = { onNavigate(Destination.CALM) })
        ProblemsSection(state.health)
        SectionTitle(stringResource(R.string.section_strength))
        GlassGroup { StrengthSettings(state, onChange, onNavigate) }
        Paragraph(stringResource(R.string.strength_weakening_note))
        state.oemGuide?.let { DeviceGuide(it) }
        AppearanceSection(themeMode, onThemeMode)
        AboutSection(onNavigate)
        if (state.settings.isOn) {
            GlassButton(
                text = stringResource(R.string.turn_off),
                onClick = onTurnOff,
                contentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.lg)
                    .testTag(TestTags.HOME_TURN_OFF),
            )
        }
    }
}

@Composable
private fun StatusHero(state: SabrUiState, onTurnOn: () -> Unit, onRestart: () -> Unit) {
    val isStalled = state.settings.isOn && !state.isProtectionRunning
    var showStall by remember { mutableStateOf(false) }
    LaunchedEffect(isStalled) {
        showStall = false
        if (isStalled) {
            delay(STALL_GRACE_MILLIS)
            showStall = true
        }
    }
    val glass = LocalGlass.current
    val title = when {
        !state.isFilterReady -> stringResource(R.string.home_status_error)
        state.settings.isOn -> stringResource(R.string.home_status_on)
        else -> stringResource(R.string.home_status_off)
    }
    val hue = when {
        !state.isFilterReady || showStall -> glass.orbAlert
        state.settings.isOn -> glass.orbOn
        else -> glass.orbOff
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.md)
            .testTag(TestTags.HOME_STATUS),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        GlassOrb(
            hue = hue,
            breathing = state.settings.isOn && state.isFilterReady,
            modifier = Modifier.clearAndSetSemantics { },
        ) {
            OrbLabel(state)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        StatusLines(state, onTurnOn)
        Spacer(Modifier.height(Spacing.xs))
        StatusAlerts(state, showStall, onRestart)
    }
}

@Composable
private fun StatusLines(state: SabrUiState, onTurnOn: () -> Unit) {
    if (state.settings.isOn) {
        Text(
            text = pluralStringResource(R.plurals.home_streak, state.dayNumber, state.dayNumber),
            style = MaterialTheme.typography.titleMedium,
            color = LocalGlass.current.accent,
        )
        Text(
            text = pluralStringResource(R.plurals.home_blocked_today, state.blockedToday, state.blockedToday),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        PrimaryButton(
            text = stringResource(R.string.home_turn_on),
            onClick = onTurnOn,
            modifier = Modifier
                .padding(top = Spacing.sm)
                .widthIn(min = 240.dp),
        )
    }
}

@Composable
private fun StatusAlerts(state: SabrUiState, showStall: Boolean, onRestart: () -> Unit) {
    AnimatedVisibility(
        visible = showStall,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        AlertCard(stringResource(R.string.home_not_running)) {
            PrimaryButton(
                stringResource(R.string.home_restart),
                onClick = onRestart,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (!state.isFilterReady) AlertCard(stringResource(R.string.home_status_error_detail))
    if (state.isTampered) AlertCard(stringResource(R.string.home_status_tampered))
}

@Composable
private fun OrbLabel(state: SabrUiState) {
    val onOrb = Color.White
    val glint = Shadow(Color.Black.copy(alpha = 0.25f), offset = Offset(0f, 2f), blurRadius = 8f)
    when {
        !state.isFilterReady -> Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = onOrb,
            modifier = Modifier.size(44.dp),
        )
        state.settings.isOn -> AnimatedContent(
            targetState = state.dayNumber,
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
            },
            label = "dayNumber",
        ) { day ->
            Text(
                text = day.toString(),
                style = MaterialTheme.typography.displayLarge.copy(shadow = glint),
                color = onOrb,
            )
        }
        else -> Text(
            text = stringResource(R.string.tile_off_subtitle),
            style = MaterialTheme.typography.headlineSmall.copy(shadow = glint),
            color = onOrb,
        )
    }
}

@Composable
private fun StrugglingCard(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        tint = scheme.primaryContainer.copy(alpha = if (LocalGlass.current.isDark) 0.5f else 0.7f),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            IconTile(Icons.Filled.Favorite)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.home_struggling),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onPrimaryContainer,
                )
                Text(
                    stringResource(R.string.home_struggling_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Chevron()
        }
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
    }
}

private const val STALL_GRACE_MILLIS = 3_000L

internal fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

fun Context.openFirstAvailable(intents: List<Intent>): Boolean =
    intents.any { intent -> runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
