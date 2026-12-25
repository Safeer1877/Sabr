package app.sabr.core.journey

import app.sabr.core.guard.GuardSettings
import app.sabr.core.protection.ProtectionSettings
import java.time.Instant
import java.time.ZoneId

/** Something that would help this user, going by their own notes. It only ever makes protection stronger. */
enum class Suggestion {
    /** Evenings and nights are hardest: let the distracting apps rest at night. */
    NIGHT_GUARD,

    /** It begins with scrolling: hide Reels and Shorts. */
    HIDE_SHORT_VIDEOS,

    /** It keeps happening while alone: let someone trusted hold the key. */
    ALLY,

    /** Focus was turned off more than once in a short time: take a longer breath before it. */
    LONGER_WAIT,
}

object Guidance {
    private const val LOOSENED_OFTEN = 2
    private const val SHORT_WAIT = 15

    /** The one suggestion that fits best, or null when the notes do not honestly show one. */
    fun suggest(
        journey: Journey,
        settings: ProtectionSettings,
        zone: ZoneId,
        now: Instant = Instant.now(),
    ): Suggestion? {
        val pattern = journey.pattern(zone, now)
        val guard = settings.guard
        val loosened = journey.moments.takeLast(RECENT).count { it.kind == MomentKind.LOOSENED }
        return when {
            pattern.trigger == Trigger.SCROLLING && !guard.hideShortVideos -> Suggestion.HIDE_SHORT_VIDEOS
            pattern.dayPart in setOf(DayPart.LATE_NIGHT, DayPart.EVENING) && !guard.restsAtNight -> Suggestion.NIGHT_GUARD
            pattern.trigger == Trigger.ALONE && settings.allyLock == null -> Suggestion.ALLY
            loosened >= LOOSENED_OFTEN && settings.cooldownMinutes < SHORT_WAIT -> Suggestion.LONGER_WAIT
            else -> null
        }
    }

    private const val RECENT = 10
    private val GuardSettings.restsAtNight: Boolean get() = night != null && pausedApps.isNotEmpty()
}
