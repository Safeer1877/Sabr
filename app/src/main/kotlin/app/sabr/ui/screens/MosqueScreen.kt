package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.core.prayer.MosqueTimes
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.prayer.PrayerTime
import app.sabr.prayer.clock
import app.sabr.prayer.label
import app.sabr.ui.PrayerDay
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.reading.RoundButton
import java.time.ZoneId

/** The times on the board of the user's own mosque. */
@Composable
fun MosqueScreen(settings: PrayerSettings, day: PrayerDay, onSave: (PrayerSettings) -> Unit, onBack: () -> Unit) {
    val mosque = settings.mosque
    val save = { times: MosqueTimes -> onSave(settings.copy(mosque = times)) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.mosque_title), onBack)
        Paragraph(stringResource(R.string.mosque_intro))
        SectionTitle(stringResource(R.string.prayer_jumuah))
        JumuahPills(mosque.jumuah) { save(mosque.copy(jumuah = it)) }
        SectionTitle(stringResource(R.string.prayer_maghrib))
        Paragraph(stringResource(R.string.mosque_maghrib))
        ChoicePills(
            options = MAGHRIB_CHOICES,
            selected = mosque.prayers[PrayerName.MAGHRIB],
            label = {
                if (it == null) {
                    stringResource(R.string.mosque_not_set)
                } else {
                    stringResource(R.string.strength_cooldown_minutes, it)
                }
            },
            onSelect = { save(mosque.with(PrayerName.MAGHRIB, it)) },
        )
        SectionTitle(stringResource(R.string.mosque_others))
        RowGroup {
            day.times.filter { it.name.isPrayer && it.name != PrayerName.MAGHRIB }.forEach { time ->
                MosqueRow(time, mosque.prayers[time.name]) { save(mosque.with(time.name, it)) }
            }
        }
    }
}

/** When Jumu'ah is prayed: the usual times with one tap, any other with the phone's clock. */
@Composable
internal fun JumuahPills(chosen: Int?, onChoose: (Int?) -> Unit) {
    val context = LocalContext.current
    val isOther = chosen != null && chosen !in MosqueTimes.JUMUAH_CHOICES
    // The chosen time takes the place of "another time", and is still the way to change it.
    ChoicePills(
        options = MosqueTimes.JUMUAH_CHOICES + ANOTHER,
        selected = if (isOther) ANOTHER else chosen ?: NONE,
        label = {
            if (it != ANOTHER) {
                context.clock(it)
            } else if (isOther) {
                context.clock(chosen)
            } else {
                stringResource(R.string.mosque_other_time)
            }
        },
        onSelect = {
            if (it == ANOTHER) context.pickTime(chosen ?: MosqueTimes.JUMUAH_USUAL, onChoose) else onChoose(it)
        },
    )
}

@Composable
private fun MosqueRow(time: PrayerTime, minute: Int?, onChange: (Int?) -> Unit) {
    val context = LocalContext.current
    val name = stringResource(time.name.label())
    SettingRow(
        title = name,
        detail = minute?.let { context.clock(it) } ?: stringResource(R.string.mosque_not_set),
        onClick = { context.pickTime(minute ?: suggestion(time), onChange) },
        trailing = {
            if (minute == null) {
                Chevron()
            } else {
                RoundButton(Icons.Filled.Close, stringResource(R.string.mosque_remove, name), { onChange(null) })
            }
        },
    )
}

/** The next quarter of an hour at least ten minutes after the prayer begins. */
private fun suggestion(time: PrayerTime): Int {
    val begins = time.at.atZone(ZoneId.systemDefault())
    val earliest = begins.hour * MINUTES_PER_HOUR + begins.minute + LEAST_WAIT
    return (earliest + QUARTER - 1) / QUARTER * QUARTER % MINUTES_PER_DAY
}

private fun MosqueTimes.with(name: PrayerName, minute: Int?): MosqueTimes =
    copy(prayers = if (minute == null) prayers - name else prayers + (name to minute))

private const val ANOTHER = -1
private const val NONE = -2
private const val LEAST_WAIT = 10
private const val QUARTER = 15
private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 1_440
private val MAGHRIB_CHOICES = listOf(null, 0, 3, 5, 10, 15)
