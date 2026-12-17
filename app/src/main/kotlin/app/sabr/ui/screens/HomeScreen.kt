package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.core.cooldown.Cooldown
import app.sabr.core.protection.ProtectionSettings
import app.sabr.system.OemBackgroundGuide
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    state: SabrUiState,
    onTurnOn: () -> Unit,
    onRestart: () -> Unit,
    onChange: (ProtectionSettings) -> Unit,
    onTurnOff: () -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.xl),
    ) {
        StatusHeader(state, onTurnOn, onRestart)
        if (state.settings.isOn) SetupCard(state.health)
        SettingRow(
            title = stringResource(R.string.home_struggling),
            detail = stringResource(R.string.home_struggling_detail),
            onClick = { onNavigate(Destination.CALM) },
            leading = {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
        )
        HorizontalDivider()
        ProblemsSection(state.health)
        SectionTitle(stringResource(R.string.section_strength))
        StrengthSettings(state, onChange, onNavigate)
        state.oemGuide?.let { DeviceGuide(it) }
        AboutSection(onNavigate)
        if (state.settings.isOn) {
            OutlinedButton(
                onClick = onTurnOff,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.md)
                    .testTag(TestTags.HOME_TURN_OFF),
            ) {
                Text(stringResource(R.string.turn_off), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun StatusHeader(state: SabrUiState, onTurnOn: () -> Unit, onRestart: () -> Unit) {
    val isStalled = state.settings.isOn && !state.isProtectionRunning
    var showStall by remember { mutableStateOf(false) }
    LaunchedEffect(isStalled) {
        showStall = false
        if (isStalled) {
            delay(STALL_GRACE_MILLIS)
            showStall = true
        }
    }
    val title = when {
        !state.isFilterReady -> stringResource(R.string.home_status_error)
        state.settings.isOn -> stringResource(R.string.home_status_on)
        else -> stringResource(R.string.home_status_off)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.lg)
            .testTag(TestTags.HOME_STATUS),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(text = title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        if (state.settings.isOn) {
            Text(
                text = pluralStringResource(R.plurals.home_streak, state.dayNumber, state.dayNumber),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = pluralStringResource(R.plurals.home_blocked_today, state.blockedToday, state.blockedToday),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Button(onClick = onTurnOn) { Text(stringResource(R.string.home_turn_on)) }
        }
        if (showStall) {
            Text(stringResource(R.string.home_not_running), color = MaterialTheme.colorScheme.error)
            Button(onClick = onRestart) { Text(stringResource(R.string.home_restart)) }
        }
        if (!state.isFilterReady) {
            Text(stringResource(R.string.home_status_error_detail), color = MaterialTheme.colorScheme.error)
        }
        if (state.isTampered) {
            Text(stringResource(R.string.home_status_tampered), color = MaterialTheme.colorScheme.error)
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
    SettingRow(
        title = stringResource(R.string.strength_family),
        detail = stringResource(R.string.strength_family_detail),
        trailing = {
            Switch(
                checked = settings.useFamilyResolver,
                onCheckedChange = { onChange(settings.copy(useFamilyResolver = it)) },
            )
        },
    )
    SettingRow(
        title = stringResource(R.string.strength_social),
        detail = stringResource(R.string.strength_social_detail),
        trailing = {
            Switch(
                checked = settings.blockSocialApps,
                onCheckedChange = { onChange(settings.copy(blockSocialApps = it)) },
            )
        },
    )
    SettingRow(
        title = stringResource(R.string.strength_cooldown),
        detail = stringResource(R.string.strength_cooldown_detail),
    )
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Cooldown.ALLOWED_MINUTES.forEach { minutes ->
            FilterChip(
                selected = settings.cooldownMinutes == minutes,
                onClick = { onChange(settings.copy(cooldownMinutes = minutes)) },
                label = { Text(stringResource(R.string.strength_cooldown_minutes, minutes)) },
            )
        }
    }
    SettingRow(
        title = stringResource(R.string.strength_hardened),
        detail = stringResource(
            if (settings.hardenedMode && state.isDeviceOwner) R.string.strength_hardened_on else R.string.strength_hardened_off,
        ),
        onClick = { onNavigate(Destination.HARDENED) },
        leading = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
    AllowlistRow(settings.allowedHosts.size, onNavigate)
    Paragraph(stringResource(R.string.strength_weakening_note))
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
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

@Composable
private fun DeviceGuide(guide: OemBackgroundGuide) {
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.section_device))
    SettingRow(
        title = stringResource(R.string.device_guide, guide.brand),
        detail = stringResource(R.string.device_guide_detail),
        onClick = {
            context.openFirstAvailable(
                guide.screens.map { Intent().setComponent(it) } + appDetailsIntent(context),
            )
        },
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

@Composable
private fun AboutSection(onNavigate: (Destination) -> Unit) {
    val context = LocalContext.current
    val sourceUrl = stringResource(R.string.about_source_url)
    SectionTitle(stringResource(R.string.section_about))
    SettingRow(title = stringResource(R.string.about_privacy), detail = stringResource(R.string.about_privacy_detail))
    SettingRow(
        title = stringResource(R.string.about_diagnostics),
        detail = stringResource(R.string.about_diagnostics_detail),
        onClick = { onNavigate(Destination.DIAGNOSTICS) },
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
    SettingRow(
        title = stringResource(R.string.about_source),
        detail = stringResource(R.string.about_source_detail),
        onClick = { context.openFirstAvailable(listOf(Intent(Intent.ACTION_VIEW, sourceUrl.toUri()))) },
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

private const val STALL_GRACE_MILLIS = 3_000L

internal fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

fun Context.openFirstAvailable(intents: List<Intent>): Boolean =
    intents.any { intent -> runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
