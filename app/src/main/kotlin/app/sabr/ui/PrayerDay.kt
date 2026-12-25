package app.sabr.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.core.graphics.get
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.core.practice.NextStep
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerTime
import app.sabr.core.window.Light
import app.sabr.core.window.SunPath
import app.sabr.prayer.clock
import app.sabr.ui.window.sculptedTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Today's prayers as they stand at [now]. Empty where the user has not chosen a city. */
class PrayerDay(
    val now: Instant,
    val today: LocalDate,
    val times: List<PrayerTime>,
    val next: PrayerTime?,
    val sky: Light,
    val isEstimated: Boolean = false,
) {
    val minutesLeft: Long get() = next?.let { Duration.between(now, it.moment).toMinutes() + 1 } ?: 0

    /** The next prayer's time and the day's course around it, for the window. */
    fun sun(context: Context): SunPath? {
        val upcoming = next ?: return null
        val first = times.firstOrNull()?.at ?: return null
        val length = Duration.between(first, times.last().at).toMillis().coerceAtLeast(1)
        return SunPath(
            time = sculptedTime(context.clock(upcoming.moment)),
            places = times.map { Duration.between(first, it.at).toMillis().toFloat() / length },
            // After Isha the next prayer is tomorrow's Fajr, where the path begins again.
            next = times.indexOfFirst { it.at == upcoming.at }.coerceAtLeast(0),
        )
    }
}

@Composable
fun rememberPrayerDay(calculator: PrayerCalculator?): PrayerDay {
    val now by produceState(Instant.now()) {
        while (true) {
            delay(REFRESH_MILLIS)
            value = Instant.now()
        }
    }
    return remember(calculator, now) {
        val zone = ZoneId.systemDefault()
        val today = now.atZone(zone).toLocalDate()
        PrayerDay(
            now = now,
            today = today,
            times = calculator?.timesOn(today).orEmpty(),
            next = calculator?.next(now, zone),
            isEstimated = calculator?.isEstimated(today) == true,
            sky = calculator?.let { Light.of(it.timesAround(now, zone), now) } ?: Light.of(LocalTime.now(zone)),
        )
    }
}

private const val REFRESH_MILLIS = 10_000L

/** Morning lasts until midday, which in summer may be long after noon. */
@Composable
fun rememberIsBeforeMidday(calculators: StateFlow<PrayerCalculator?>): Boolean {
    val calculator by calculators.collectAsStateWithLifecycle()
    return remember(calculator) {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        NextStep(calculator?.timesAround(now, zone).orEmpty(), now, zone).isBeforeMidday
    }
}
