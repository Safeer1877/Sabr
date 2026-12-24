package app.sabr.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.prayer.HijriDate
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.prayer.PrayerTime
import app.sabr.prayer.clock
import app.sabr.prayer.label
import app.sabr.ui.Destination
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.PrayerDay
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.window.StageSpace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun PrayerScreen(
    settings: PrayerSettings?,
    day: PrayerDay,
    onRemind: (Boolean) -> Unit,
    onNavigate: (Destination) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    PlacePage(scroll) {
        StageSpace(fromTop = true)
        if (settings == null) {
            UnderStage(stringResource(R.string.tab_prayer), stringResource(R.string.prayer_intro))
            PrimaryButton(
                text = stringResource(R.string.prayer_choose_city),
                onClick = { onNavigate(Destination.CITY) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg),
            )
        } else {
            UnderStage(nextPrayerText(day), hijriText(day.today), Modifier.padding(bottom = Spacing.md))
            if (isAway(settings, day.now)) {
                Notice(
                    stringResource(R.string.prayer_away, settings.city.name),
                    onClick = { onNavigate(Destination.CITY) },
                )
            }
            day.times.forEach { TimeLine(it, isPast = !it.at.isAfter(day.now), isNext = it.at == day.next?.at) }
            PrayerOptions(settings, onRemind, onNavigate)
            Paragraph(stringResource(R.string.prayer_note), Modifier.padding(top = Spacing.md))
        }
        HorizonSpace()
    }
}

@Composable
private fun nextPrayerText(day: PrayerDay): String {
    val next = day.next ?: return stringResource(R.string.prayer_no_times)
    val name = stringResource(next.name.label())
    val hours = (day.minutesLeft / MINUTES_PER_HOUR).toInt()
    val minutes = (day.minutesLeft % MINUTES_PER_HOUR).toInt()
    return if (hours == 0) {
        stringResource(R.string.prayer_begins_minutes, name, minutes)
    } else {
        stringResource(R.string.prayer_begins_hours, name, hours, minutes)
    }
}

@Composable
private fun hijriText(today: LocalDate): String {
    val date = HijriDate.of(today)
    val months = stringArrayResource(R.array.hijri_months)
    return stringResource(R.string.prayer_hijri, date.day, months[date.month - 1], date.year)
}

/** What has passed steps back, and the next prayer stands out by size alone. */
@Composable
private fun TimeLine(time: PrayerTime, isPast: Boolean, isNext: Boolean) {
    val type = MaterialTheme.typography
    val style = when {
        isNext -> type.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
        isPast -> type.titleMedium.copy(fontWeight = FontWeight.Medium)
        else -> type.titleMedium
    }
    val color = LocalWindowColors.current.run { if (isPast) inkSoft else ink }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .padding(horizontal = Spacing.lg, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(time.name.label()), style = style, color = color, modifier = Modifier.weight(1f))
        Text(LocalContext.current.clock(time.at), style = style, color = color)
    }
}

@Composable
private fun PrayerOptions(settings: PrayerSettings, onRemind: (Boolean) -> Unit, onNavigate: (Destination) -> Unit) {
    RowGroup(Modifier.padding(top = Spacing.md)) {
        SettingRow(
            title = stringResource(R.string.qibla_title),
            detail = stringResource(R.string.qibla_row),
            onClick = { onNavigate(Destination.QIBLA) },
            trailing = { Chevron() },
        )
        SwitchRow(
            title = stringResource(R.string.prayer_remind),
            detail = stringResource(R.string.prayer_remind_detail),
            checked = settings.remind,
            onCheckedChange = onRemind,
        )
        SettingRow(
            title = stringResource(R.string.prayer_settings),
            detail = stringResource(
                R.string.prayer_settings_row,
                settings.city.name,
                stringResource(settings.method.label()),
            ),
            onClick = { onNavigate(Destination.PRAYER_SETTINGS) },
            trailing = { Chevron() },
        )
    }
}

/** The phone's clock and the chosen city's clock differ, so the user has probably travelled. */
private fun isAway(settings: PrayerSettings, now: Instant): Boolean = runCatching {
    ZoneId.of(settings.city.timeZone).rules.getOffset(now) != ZoneId.systemDefault().rules.getOffset(now)
}.getOrDefault(false)

private const val MINUTES_PER_HOUR = 60
