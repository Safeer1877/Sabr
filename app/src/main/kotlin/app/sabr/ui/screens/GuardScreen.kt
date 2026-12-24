package app.sabr.ui.screens

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import app.sabr.ui.window.StageSpace
import java.util.Calendar

/** What Sabr does inside other apps. Everything is off until the user turns it on. */
@Composable
fun GuardScreen(
    state: SabrUiState,
    onChange: (GuardSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    val guard = state.settings.guard
    val layers = state.guardLayers()
    PlacePage(scroll) {
        StageSpace(fromTop = true)
        UnderStage(
            stringResource(R.string.guard_layers, layers.count { it }, layers.size),
            stringResource(R.string.guard_layers_detail),
            Modifier.padding(bottom = Spacing.md),
        )
        when {
            !state.settings.isOn -> Notice(stringResource(R.string.guard_needs_focus), onClick = {
                onNavigate(Destination.HOME)
            })
            SetupStep.GUARD in state.health.pendingSteps -> Notice(
                stringResource(R.string.guard_needs_permission),
                onClick = { onNavigate(Destination.GUARD_SETUP) },
            )
            Problem.SHIELD_FAILED in state.health.problems -> Notice(stringResource(R.string.problem_shield_detail))
        }
        SettingRow(stringResource(R.string.guard_websites), stringResource(R.string.guard_websites_detail))
        PictureGroup(guard, onChange, onNavigate)
        SwitchRow(
            title = stringResource(R.string.guard_short_videos),
            detail = stringResource(R.string.guard_short_videos_detail),
            checked = guard.hideShortVideos,
            onCheckedChange = { onChange(guard.copy(hideShortVideos = it)) },
            modifier = Modifier.testTag(TestTags.GUARD_SHORT_VIDEOS),
        )
        SwitchRow(
            title = stringResource(R.string.guard_browsers),
            detail = stringResource(R.string.guard_browsers_detail),
            checked = guard.checkBrowsers,
            onCheckedChange = { onChange(guard.copy(checkBrowsers = it)) },
        )
        SectionTitle(stringResource(R.string.guard_section_rest))
        RestGroup(guard, state.hasCity, onChange, onNavigate)
        SectionTitle(stringResource(R.string.guard_section_ally))
        AllyRow(state.settings.allyLock != null, onNavigate)
        Paragraph(stringResource(R.string.guard_limits), Modifier.padding(top = Spacing.md))
        HorizonSpace()
    }
}

/**
 * One arch for each layer of protection, lit only while that layer truly works: focus must be on, and
 * what happens inside other apps also needs Android's permission. The websites come first.
 */
fun SabrUiState.guardLayers(): List<Boolean> {
    val guard = settings.guard
    val rests = guard.pausedApps.isNotEmpty()
    val inApps = listOfNotNull(
        (guard.shieldLevel != ShieldLevel.OFF && Problem.SHIELD_FAILED !in health.problems).takeIf {
            ScreenCapture.isSupported
        },
        guard.hideShortVideos,
        guard.checkBrowsers,
        guard.pauseAtPrayer && rests && hasCity,
        guard.night != null && rests,
    )
    return listOf(settings.isOn && isFilterReady) + inApps.map { it && settings.isOn && isGuardAllowed }
}

@Composable
private fun PictureGroup(guard: GuardSettings, onChange: (GuardSettings) -> Unit, onNavigate: (Destination) -> Unit) {
    RowGroup {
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
            )
        }
        if (ScreenCapture.isSupported && guard.shieldLevel != ShieldLevel.OFF) {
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
    RowGroup {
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
        trailing = { Chevron() },
    )
}

private const val MINUTES_PER_HOUR = 60
private val defaultNight = NightWindow(startMinute = 22 * MINUTES_PER_HOUR + 30, endMinute = 4 * MINUTES_PER_HOUR + 30)
