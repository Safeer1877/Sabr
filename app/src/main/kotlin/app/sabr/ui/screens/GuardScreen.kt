package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.guard.ScreenCapture
import app.sabr.system.Problem
import app.sabr.system.SetupStep
import app.sabr.ui.Destination
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop
import app.sabr.ui.window.stageShare

/** What Sabr does inside other apps. Everything is off until the user turns it on. */
@Composable
fun GuardScreen(
    state: SabrUiState,
    onChange: (GuardSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    suggestion: @Composable () -> Unit = {},
) {
    val guard = state.settings.guard
    val layers = state.guardLayers()
    val wide = Modifier.fillMaxWidth()
    // Without the permission none of the switches does anything, and they must not look as if they did.
    val isWaiting = SetupStep.GUARD in state.health.pendingSteps
    val onWaiting = { onNavigate(Destination.GUARD_SETUP) }.takeIf { isWaiting }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.heart_guard), onBack)
        StageSpace(above = safeTop() + GUARD_HEADER.dp, share = stageShare() - GUARD_LOWER)
        UnderStage(
            stringResource(R.string.guard_layers, layers.count { it }, layers.size),
            stringResource(R.string.guard_layers_detail),
            Modifier.padding(bottom = Spacing.md),
        )
        when {
            !state.settings.isOn -> Notice(stringResource(R.string.guard_needs_focus), onClick = {
                onNavigate(Destination.HOME)
            })
            isWaiting -> Notice(stringResource(R.string.guard_needs_permission)) {
                PrimaryButton(stringResource(R.string.guard_setup_title), { onNavigate(Destination.GUARD_SETUP) }, wide)
            }
            Problem.SHIELD_FAILED in state.health.problems -> Notice(stringResource(R.string.problem_shield_detail))
        }
        if (state.settings.isOn) suggestion()
        SettingRow(stringResource(R.string.guard_websites), stringResource(R.string.guard_websites_detail))
        PictureGroup(guard, onChange, onNavigate)
        SwitchRow(
            title = stringResource(R.string.guard_short_videos),
            detail = stringResource(R.string.guard_short_videos_detail),
            checked = guard.hideShortVideos,
            onCheckedChange = { onChange(guard.copy(hideShortVideos = it)) },
            onWaiting = onWaiting,
            modifier = Modifier.testTag(TestTags.GUARD_SHORT_VIDEOS),
        )
        SwitchRow(
            title = stringResource(R.string.guard_browsers),
            detail = stringResource(R.string.guard_browsers_detail),
            checked = guard.checkBrowsers,
            onCheckedChange = { onChange(guard.copy(checkBrowsers = it)) },
            onWaiting = onWaiting,
        )
        SectionTitle(stringResource(R.string.guard_section_rest))
        RestGroup(state, onWaiting, onChange, onNavigate)
        SectionTitle(stringResource(R.string.guard_section_door))
        SwitchRow(
            title = stringResource(R.string.guard_door),
            detail = stringResource(R.string.guard_door_detail),
            checked = guard.holdsDoor,
            onCheckedChange = { onChange(guard.copy(holdsDoor = it)) },
            onWaiting = onWaiting,
            modifier = Modifier.testTag(TestTags.GUARD_DOOR),
        )
        AllyRow(state.settings.allyLock != null, onNavigate)
        Paragraph(stringResource(R.string.guard_limits), Modifier.padding(top = Spacing.md))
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
    state: SabrUiState,
    onWaiting: (() -> Unit)?,
    onChange: (GuardSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val guard = state.settings.guard
    val hasCity = state.hasCity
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
            onWaiting = onWaiting,
        )
        SwitchRow(
            title = stringResource(R.string.guard_night),
            detail = stringResource(R.string.guard_night_detail),
            checked = guard.night != null,
            onCheckedChange = { onChange(guard.copy(night = if (it) NightWindow.USUAL else null)) },
            onWaiting = onWaiting,
        )
        guard.night?.let { night ->
            TimeRow(stringResource(R.string.guard_night_from), night.startMinute) {
                onChange(guard.copy(night = night.copy(startMinute = it)))
            }
            TimeRow(stringResource(R.string.guard_night_until), night.endMinute) {
                onChange(guard.copy(night = night.copy(endMinute = it)))
            }
        }
        DayGroup(guard, state.minutesUsedToday, onWaiting, onChange)
    }
}

@Composable
private fun DayGroup(
    guard: GuardSettings,
    minutesUsed: Int,
    onWaiting: (() -> Unit)?,
    onChange: (GuardSettings) -> Unit,
) {
    val minutes = guard.dayMinutes
    SwitchRow(
        title = stringResource(R.string.guard_day),
        detail = if (minutes == null) {
            stringResource(R.string.guard_day_detail)
        } else {
            stringResource(R.string.guard_day_used, minutesUsed.coerceAtMost(minutes), minutes)
        },
        checked = minutes != null,
        onCheckedChange = { onChange(guard.copy(dayMinutes = if (it) GuardSettings.DAY_USUAL else null)) },
        onWaiting = onWaiting,
    )
    if (minutes != null) {
        ChoicePills(
            options = GuardSettings.DAY_CHOICES,
            selected = minutes,
            label = { stringResource(R.string.strength_cooldown_minutes, it) },
            onSelect = { onChange(guard.copy(dayMinutes = it)) },
        )
    }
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

private const val GUARD_HEADER = 72

/** The page has a title of its own above the arches, so they stand on a little less room. */
private const val GUARD_LOWER = 0.06f
