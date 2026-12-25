package app.sabr.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.prayer.HijriDate
import app.sabr.core.prayer.MosqueTimes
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
    onNavigate: (Destination) -> Unit,
    onSave: (PrayerSettings) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    PlacePage(scroll) {
        StageSpace(above = placeTop())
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
            day.next?.takeIf { it.isJumuah && settings.mosque.jumuah == null }?.let {
                JumuahQuestion(
                    it,
                    settings,
                    onSave,
                )
            }
            if (day.isEstimated) Notice(stringResource(R.string.prayer_estimated))
            val onMosque = { onNavigate(Destination.MOSQUE) }
            day.times.forEach {
                TimeLine(it, isPast = !it.moment.isAfter(day.now), isNext = it.at == day.next?.at)
                if (it.isOvertaken(
                        settings.mosque,
                    )
                ) {
                    Notice(stringResource(R.string.prayer_mosque_stale), onClick = onMosque)
                }
            }
            PrayerOptions(settings, onNavigate)
            Paragraph(stringResource(R.string.prayer_note), Modifier.padding(top = Spacing.md))
        }
    }
}

@Composable
private fun nextPrayerText(day: PrayerDay): String {
    val next = day.next ?: return stringResource(R.string.prayer_no_times)
    val name = stringResource(next.label())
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
    val colors = LocalWindowColors.current
    val color = if (isPast) colors.inkSoft else colors.ink
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .padding(horizontal = Spacing.lg, vertical = 11.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(time.label()), style = style, color = color, modifier = Modifier.weight(1f))
            Text(context.clock(time.moment), style = style, color = color)
        }
        time.mosqueAt?.let {
            val text = if (time.isJumuah) R.string.prayer_jumuah_begins else R.string.prayer_at_mosque
            Text(
                stringResource(text, context.clock(if (time.isJumuah) time.at else it)),
                style = type.bodyLarge,
                color = colors.inkSoft,
            )
        }
    }
}

/** Shown on Fridays until it is answered, because the start of Dhuhr is not when anyone prays Jumu'ah. */
@Composable
private fun JumuahQuestion(time: PrayerTime, settings: PrayerSettings, onSave: (PrayerSettings) -> Unit) {
    Column(Modifier.padding(bottom = Spacing.md)) {
        Paragraph(stringResource(R.string.prayer_jumuah_why, LocalContext.current.clock(time.at)))
        Text(
            stringResource(R.string.prayer_jumuah_ask),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm),
        )
        JumuahPills(chosen = null) { onSave(settings.copy(mosque = settings.mosque.copy(jumuah = it))) }
    }
}

/** The mosque's time is known, but lies outside the prayer: the board must have changed since. */
private fun PrayerTime.isOvertaken(mosque: MosqueTimes): Boolean =
    mosqueAt == null && (if (isJumuah) mosque.jumuah else mosque.prayers[name]) != null

@Composable
private fun PrayerOptions(settings: PrayerSettings, onNavigate: (Destination) -> Unit) {
    RowGroup(Modifier.padding(top = Spacing.md)) {
        SettingRow(
            title = stringResource(R.string.qibla_title),
            detail = stringResource(R.string.qibla_row),
            onClick = { onNavigate(Destination.QIBLA) },
            trailing = { Chevron() },
        )
        SettingRow(
            title = stringResource(R.string.mosque_title),
            detail = stringResource(R.string.mosque_row),
            onClick = { onNavigate(Destination.MOSQUE) },
            trailing = { Chevron() },
        )
        SettingRow(
            title = stringResource(R.string.reminders_title),
            detail = stringResource(if (settings.remind) R.string.reminders_row_on else R.string.reminders_row_off),
            onClick = { onNavigate(Destination.REMINDERS) },
            trailing = { Chevron() },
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
