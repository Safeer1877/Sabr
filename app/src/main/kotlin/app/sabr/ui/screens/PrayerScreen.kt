package app.sabr.ui.screens

import android.content.Context
import android.icu.text.DateFormatSymbols
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.core.prayer.HijriDate
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.prayer.PrayerTime
import app.sabr.prayer.label
import app.sabr.ui.Destination
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SculptedText
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

@Composable
fun PrayerScreen(settings: PrayerSettings?, onRemind: (Boolean) -> Unit, onNavigate: (Destination) -> Unit) {
    ScreenColumn {
        if (settings == null) {
            TabTitle(stringResource(R.string.tab_prayer), stringResource(R.string.prayer_intro))
            PrimaryButton(
                text = stringResource(R.string.prayer_choose_city),
                onClick = { onNavigate(Destination.CITY) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.md),
            )
        } else {
            val now by rememberNow()
            val calculator = remember(settings) { PrayerCalculator(settings) }
            val zone = ZoneId.systemDefault()
            val today = now.atZone(zone).toLocalDate()
            val times = remember(settings, today) { calculator.timesOn(today) }
            NextPrayer(calculator.next(now, zone), now)
            HijriLine(today)
            if (isAway(settings, now)) {
                AlertCard(
                    stringResource(R.string.prayer_away, settings.city.name),
                    onClick = { onNavigate(Destination.CITY) },
                )
            }
            GlassGroup {
                times.forEachIndexed { index, time ->
                    if (index > 0) GroupDivider()
                    TimeLine(
                        time,
                        isNext = time.at.isAfter(now) && times.none { it.at.isAfter(now) && it.at.isBefore(time.at) },
                    )
                }
            }
            if (times.isEmpty()) Paragraph(stringResource(R.string.prayer_no_times))
            PrayerOptions(settings, onRemind, onNavigate)
            Paragraph(stringResource(R.string.prayer_note))
        }
        TabBarSpace()
    }
}

@Composable
private fun NextPrayer(next: PrayerTime?, now: Instant) {
    if (next == null) return
    val context = LocalContext.current
    val minutes = Duration.between(now, next.at).toMinutes() + 1
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(next.name.label()),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SculptedText(context.clock(next.at), MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.prayer_in, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HijriLine(today: LocalDate) {
    val locale = ULocale.getDefault()
    val months = remember(locale) { DateFormatSymbols(IslamicCalendar(locale), locale).months }
    val date = HijriDate.of(today)
    Text(
        text = stringResource(R.string.prayer_hijri, date.day, months[date.month - 1], date.year),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.sm),
    )
}

@Composable
private fun TimeLine(time: PrayerTime, isNext: Boolean) {
    val color = if (isNext) LocalGlass.current.accent else MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.titleMedium.copy(
        fontWeight = if (isNext) FontWeight.ExtraBold else FontWeight.Medium,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.md),
    ) {
        Text(stringResource(time.name.label()), style = style, color = color, modifier = Modifier.weight(1f))
        Text(LocalContext.current.clock(time.at), style = style, color = color)
    }
}

@Composable
private fun PrayerOptions(settings: PrayerSettings, onRemind: (Boolean) -> Unit, onNavigate: (Destination) -> Unit) {
    SectionTitle(stringResource(R.string.prayer_section_more))
    GlassGroup {
        SettingRow(
            title = stringResource(R.string.qibla_title),
            detail = stringResource(R.string.qibla_row),
            onClick = { onNavigate(Destination.QIBLA) },
            leading = { IconTile(Icons.Filled.Place) },
            trailing = { Chevron() },
        )
        GroupDivider()
        SwitchRow(
            title = stringResource(R.string.prayer_remind),
            detail = stringResource(R.string.prayer_remind_detail),
            checked = settings.remind,
            onCheckedChange = onRemind,
        )
        GroupDivider()
        SettingRow(
            title = stringResource(R.string.prayer_settings),
            detail = stringResource(
                R.string.prayer_settings_row,
                settings.city.name,
                stringResource(settings.method.label()),
            ),
            onClick = { onNavigate(Destination.PRAYER_SETTINGS) },
            leading = { IconTile(Icons.Filled.Settings) },
            trailing = { Chevron() },
        )
    }
}

/** The phone's clock and the chosen city's clock differ, so the user has probably travelled. */
private fun isAway(settings: PrayerSettings, now: Instant): Boolean = runCatching {
    ZoneId.of(settings.city.timeZone).rules.getOffset(now) != ZoneId.systemDefault().rules.getOffset(now)
}.getOrDefault(false)

@Composable
private fun rememberNow() = produceState(Instant.now()) {
    while (true) {
        delay(REFRESH_MILLIS)
        value = Instant.now()
    }
}

private fun Context.clock(at: Instant): String = DateFormat.getTimeFormat(this).format(Date.from(at))

private const val MINUTES_PER_HOUR = 60
private const val REFRESH_MILLIS = 10_000L
