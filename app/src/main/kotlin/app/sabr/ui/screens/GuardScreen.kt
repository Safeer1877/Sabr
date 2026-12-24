package app.sabr.ui.screens

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.sabr.R
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.guard.ScreenCapture
import app.sabr.prayer.clock
import app.sabr.system.Problem
import app.sabr.system.SetupStep
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import java.util.Calendar

/** What Sabr does inside other apps. Everything is off until the user turns it on. */
@Composable
fun GuardScreen(state: SabrUiState, onChange: (GuardSettings) -> Unit, onNavigate: (Destination) -> Unit) {
    val guard = state.settings.guard
    ScreenColumn {
        TabTitle(stringResource(R.string.tab_guard), stringResource(R.string.guard_intro))
        when {
            !state.settings.isOn -> AlertCard(stringResource(R.string.guard_needs_focus), onClick = {
                onNavigate(Destination.HOME)
            })
            SetupStep.GUARD in state.health.pendingSteps ->
                AlertCard(
                    stringResource(R.string.guard_needs_permission),
                    onClick = { onNavigate(Destination.GUARD_SETUP) },
                )
            Problem.SHIELD_FAILED in state.health.problems -> AlertCard(stringResource(R.string.problem_shield_detail))
        }
        SectionTitle(stringResource(R.string.guard_section_pictures))
        PictureGroup(guard, onChange, onNavigate)
        SectionTitle(stringResource(R.string.guard_section_apps))
        GlassGroup {
            SwitchRow(
                title = stringResource(R.string.guard_short_videos),
                detail = stringResource(R.string.guard_short_videos_detail),
                checked = guard.hideShortVideos,
                onCheckedChange = { onChange(guard.copy(hideShortVideos = it)) },
                modifier = Modifier.testTag(TestTags.GUARD_SHORT_VIDEOS),
            )
            GroupDivider()
            SwitchRow(
                title = stringResource(R.string.guard_browsers),
                detail = stringResource(R.string.guard_browsers_detail),
                checked = guard.checkBrowsers,
                onCheckedChange = { onChange(guard.copy(checkBrowsers = it)) },
            )
        }
        SectionTitle(stringResource(R.string.guard_section_rest))
        RestGroup(guard, state.hasCity, onChange, onNavigate)
        SectionTitle(stringResource(R.string.guard_section_ally))
        GlassGroup { AllyRow(state.settings.allyLock != null, onNavigate) }
        Paragraph(stringResource(R.string.guard_limits))
        TabBarSpace()
    }
}

@Composable
private fun PictureGroup(guard: GuardSettings, onChange: (GuardSettings) -> Unit, onNavigate: (Destination) -> Unit) {
    GlassGroup {
        SettingRow(
            title = stringResource(R.string.guard_shield),
            detail = stringResource(
                when {
                    !ScreenCapture.isSupported -> R.string.guard_shield_unsupported
                    guard.shieldLevel == ShieldLevel.OFF -> R.string.guard_shield_off_detail
                    guard.shieldLevel == ShieldLevel.STANDARD -> R.string.guard_shield_standard_detail
                    ScreenCapture.seesUnderCovers -> R.string.guard_shield_strict_detail
                    else -> R.string.guard_shield_strict_older_detail
                },
            ),
        )
        if (ScreenCapture.isSupported) {
            ChoicePills(
                options = ShieldLevel.entries,
                selected = guard.shieldLevel,
                label = { stringResource(it.label()) },
                onSelect = { onChange(guard.copy(shieldLevel = it)) },
                modifier = Modifier.padding(bottom = Spacing.sm),
            )
        }
        if (ScreenCapture.isSupported && guard.shieldLevel != ShieldLevel.OFF) {
            GroupDivider()
            SettingRow(
                title = stringResource(R.string.guard_picture_apps),
                detail = if (guard.uncheckedApps.isEmpty()) {
                    stringResource(R.string.guard_picture_apps_all)
                } else {
                    pluralStringResource(
                        R.plurals.guard_picture_apps_count,
                        guard.uncheckedApps.size,
                        guard.uncheckedApps.size,
                    )
                },
                onClick = { onNavigate(Destination.PICTURE_APPS) },
                trailing = { Chevron() },
            )
        }
    }
}

private fun ShieldLevel.label(): Int = when (this) {
    ShieldLevel.OFF -> R.string.tile_off_subtitle
    ShieldLevel.STANDARD -> R.string.guard_shield_standard
    ShieldLevel.STRICT -> R.string.guard_shield_strict
}

@Composable
private fun RestGroup(
    guard: GuardSettings,
    hasCity: Boolean,
    onChange: (GuardSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    GlassGroup {
        SettingRow(
            title = stringResource(R.string.guard_paused_apps),
            detail = if (guard.pausedApps.isEmpty()) {
                stringResource(R.string.guard_paused_apps_none)
            } else {
                pluralStringResource(R.plurals.guard_paused_apps_count, guard.pausedApps.size, guard.pausedApps.size)
            },
            onClick = { onNavigate(Destination.PAUSED_APPS) },
            trailing = { Chevron() },
        )
        GroupDivider()
        SwitchRow(
            title = stringResource(R.string.guard_pause_prayer),
            detail = stringResource(
                if (hasCity) R.string.guard_pause_prayer_detail else R.string.guard_pause_prayer_city,
            ),
            checked = guard.pauseAtPrayer,
            onCheckedChange = {
                if (it && !hasCity) onNavigate(Destination.CITY) else onChange(guard.copy(pauseAtPrayer = it))
            },
        )
        GroupDivider()
        SwitchRow(
            title = stringResource(R.string.guard_night),
            detail = stringResource(R.string.guard_night_detail),
            checked = guard.night != null,
            onCheckedChange = { onChange(guard.copy(night = if (it) defaultNight else null)) },
        )
        guard.night?.let { night ->
            TimeRow(stringResource(R.string.guard_night_from), night.startMinute) {
                onChange(guard.copy(night = night.copy(startMinute = it)))
            }
            TimeRow(stringResource(R.string.guard_night_until), night.endMinute) {
                onChange(guard.copy(night = night.copy(endMinute = it)))
            }
        }
    }
}

@Composable
private fun TimeRow(title: String, minuteOfDay: Int, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val moment = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / MINUTES_PER_HOUR)
        set(Calendar.MINUTE, minuteOfDay % MINUTES_PER_HOUR)
    }
    SettingRow(
        title = title,
        detail = context.clock(moment.toInstant()),
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onPick(hour * MINUTES_PER_HOUR + minute) },
                minuteOfDay / MINUTES_PER_HOUR,
                minuteOfDay % MINUTES_PER_HOUR,
                DateFormat.is24HourFormat(context),
            ).show()
        },
        trailing = { Chevron() },
    )
}

@Composable
private fun AllyRow(hasAlly: Boolean, onNavigate: (Destination) -> Unit) {
    SettingRow(
        title = stringResource(R.string.ally_title),
        detail = stringResource(if (hasAlly) R.string.ally_row_on else R.string.ally_row_off),
        onClick = { onNavigate(Destination.ALLY) },
        leading = { IconTile(Icons.Filled.Person) },
        trailing = { Chevron() },
    )
}

/** The large title at the top of a tab. */
@Composable
fun TabTitle(title: String, detail: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg)
            .semantics { heading() },
    )
    Paragraph(detail)
}

private const val MINUTES_PER_HOUR = 60
private val defaultNight = NightWindow(startMinute = 22 * MINUTES_PER_HOUR + 30, endMinute = 4 * MINUTES_PER_HOUR + 30)
