package app.sabr.ui.screens

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.reminder.DailyReminder
import app.sabr.core.reminder.ReminderSettings
import app.sabr.core.reminder.ReminderSound
import app.sabr.prayer.label
import app.sabr.reminder.AdhanVoice
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.SoftButton
import app.sabr.ui.design.TogglePills
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.reading.RoundButton

class RemindersState(
    val callsToPrayer: Boolean,
    val hasCity: Boolean,
    /** Three daily reminders went unanswered, so they rest until the user came back. */
    val isResting: Boolean,
    val settings: ReminderSettings,
)

class RemindersActions(
    val onPrayers: (Boolean) -> Unit,
    val onChange: (ReminderSettings) -> Unit,
    val onBack: () -> Unit,
)

/** Everything Sabr may remind of, all of it chosen here and nowhere else. */
@Composable
fun RemindersScreen(state: RemindersState, actions: RemindersActions) {
    val access = rememberNotificationAccess()
    BackHandler(onBack = actions.onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.reminders_title), actions.onBack)
        Paragraph(stringResource(R.string.reminders_intro))
        val isAnythingOn = state.callsToPrayer || state.settings.daily.isNotEmpty()
        if (isAnythingOn && !access.isAllowed) {
            Notice(stringResource(R.string.reminders_blocked), action = {
                SoftButton(stringResource(R.string.setup_allow), access.ask, Modifier.fillMaxWidth())
            })
        }
        PrayerReminders(state, actions, access)
        DailyReminders(state.settings, access, actions.onChange)
    }
}

@Composable
private fun PrayerReminders(state: RemindersState, actions: RemindersActions, access: NotificationAccess) {
    val settings = state.settings
    SwitchRow(
        title = stringResource(R.string.reminders_prayers),
        detail = stringResource(if (state.hasCity) R.string.prayer_remind_detail else R.string.guard_pause_prayer_city),
        checked = state.callsToPrayer,
        onCheckedChange = {
            actions.onPrayers(it)
            if (it && state.hasCity && !access.isAllowed) access.ask()
        },
    )
    if (!state.callsToPrayer) return
    TogglePills(
        options = ReminderSettings.PRAYERS.toList(),
        chosen = settings.prayers,
        label = { stringResource(it.label()) },
        onChange = { actions.onChange(settings.copy(prayers = it)) },
    )
    SectionTitle(stringResource(R.string.reminders_sound))
    SoundChoice(settings, actions.onChange)
    SectionTitle(stringResource(R.string.reminders_before))
    ChoicePills(
        options = ReminderSettings.BEFORE_CHOICES,
        selected = settings.minutesBefore,
        label = {
            when (it) {
                0 -> stringResource(R.string.reminders_before_none)
                else -> stringResource(R.string.strength_cooldown_minutes, it)
            }
        },
        onSelect = { actions.onChange(settings.copy(minutesBefore = it)) },
    )
    Paragraph(stringResource(R.string.reminders_before_detail))
}

@Composable
private fun SoundChoice(settings: ReminderSettings, onChange: (ReminderSettings) -> Unit) {
    val listen = rememberListening()
    RowGroup(Modifier.selectableGroup()) {
        SoundRow(
            R.string.sound_silent,
            R.string.sound_silent_detail,
            null,
            listen,
            settings.sound == ReminderSound.SILENT,
        ) {
            onChange(settings.copy(sound = ReminderSound.SILENT))
        }
        SoundRow(
            R.string.sound_chime,
            R.string.sound_chime_detail,
            R.raw.chime,
            listen,
            settings.sound == ReminderSound.CHIME,
        ) {
            onChange(settings.copy(sound = ReminderSound.CHIME))
        }
        AdhanVoice.entries.forEach { voice ->
            val isChosen = settings.sound == ReminderSound.ADHAN && AdhanVoice.of(settings.voice) == voice
            SoundRow(R.string.sound_adhan, voice.label, voice.sound, listen, isChosen) {
                onChange(settings.copy(sound = ReminderSound.ADHAN, voice = voice.name))
            }
        }
    }
    if (settings.sound == ReminderSound.ADHAN) Paragraph(stringResource(R.string.sound_adhan_fajr))
}

@Composable
private fun SoundRow(
    title: Int,
    detail: Int,
    @RawRes sound: Int?,
    listening: Listening,
    isChosen: Boolean,
    onChoose: () -> Unit,
) {
    val feedback = rememberTapFeedback()
    val ink = LocalWindowColors.current.ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(isChosen, role = Role.RadioButton) {
                feedback()
                onChoose()
            }
            .heightIn(min = 72.dp)
            .padding(start = Spacing.lg, end = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RadioButton(
            isChosen,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = ink,
                unselectedColor = LocalWindowColors.current.inkSoft,
            ),
        )
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(detail),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalWindowColors.current.inkSoft,
            )
        }
        if (sound != null) {
            val isPlaying = listening.sound == sound
            RoundButton(
                if (isPlaying) Icons.Filled.Close else Icons.Filled.PlayArrow,
                stringResource(if (isPlaying) R.string.sound_stop else R.string.sound_try),
                onClick = { listening.toggle(sound) },
            )
        }
    }
}

@Composable
private fun DailyReminders(
    settings: ReminderSettings,
    access: NotificationAccess,
    onChange: (ReminderSettings) -> Unit,
) {
    SectionTitle(stringResource(R.string.reminders_daily))
    Paragraph(stringResource(R.string.reminders_daily_detail))
    RowGroup {
        DailyReminder.entries.forEach { kind ->
            val minute = settings.daily[kind]
            SwitchRow(
                title = stringResource(kind.title()),
                detail = stringResource(kind.detail()),
                checked = minute != null,
                onCheckedChange = {
                    onChange(
                        settings.copy(
                            daily = if (it) settings.daily + (kind to kind.usualMinute) else settings.daily - kind,
                        ),
                    )
                    if (it && !access.isAllowed) access.ask()
                },
            )
            if (minute != null) {
                TimeRow(stringResource(R.string.reminders_time), minute) {
                    onChange(settings.copy(daily = settings.daily + (kind to it)))
                }
            }
        }
    }
}

private fun DailyReminder.title(): Int = when (this) {
    DailyReminder.MORNING_ADHKAR -> R.string.reminders_morning
    DailyReminder.EVENING_ADHKAR -> R.string.reminders_evening
    DailyReminder.MOMENT -> R.string.moment_title
}

private fun DailyReminder.detail(): Int = when (this) {
    DailyReminder.MORNING_ADHKAR -> R.string.reminders_morning_detail
    DailyReminder.EVENING_ADHKAR -> R.string.reminders_evening_detail
    DailyReminder.MOMENT -> R.string.reminders_moment_detail
}

/** Plays a sound once so that the user can choose with their ears. */
@Stable
private class Listening(private val play: (Int, () -> Unit) -> MediaPlayer?) {
    var sound by mutableStateOf<Int?>(null)
        private set
    private var player: MediaPlayer? = null

    fun toggle(wanted: Int) {
        val wasPlaying = sound == wanted
        stop()
        if (wasPlaying) return
        player = play(wanted, ::stop)
        sound = wanted.takeIf { player != null }
    }

    fun stop() {
        player?.release()
        player = null
        sound = null
    }
}

@Composable
private fun rememberListening(): Listening {
    val context = LocalContext.current
    val listening = remember {
        Listening { sound, onEnd ->
            MediaPlayer.create(context, sound)?.apply {
                setOnCompletionListener { onEnd() }
                start()
            }
        }
    }
    DisposableEffect(listening) { onDispose { listening.stop() } }
    return listening
}
