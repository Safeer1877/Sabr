package app.sabr.core.journey

import java.time.Instant
import java.time.ZoneId
import java.util.Base64

enum class MomentKind {
    /** An urge the user sat through and let pass. */
    OVERCAME,

    /** A slip the user chose to note, to learn from it. */
    SLIPPED,
}

enum class Trigger { ALONE, TIRED, BORED, STRESSED, SAD, SCROLLING }

data class Moment(val at: Instant, val kind: MomentKind, val trigger: Trigger? = null)

enum class DayPart {
    LATE_NIGHT,
    MORNING,
    AFTERNOON,
    EVENING,
    ;

    companion object {
        private val MORNING_HOURS = 5..11
        private val AFTERNOON_HOURS = 12..16
        private val EVENING_HOURS = 17..21

        fun of(at: Instant, zone: ZoneId): DayPart = when (at.atZone(zone).hour) {
            in MORNING_HOURS -> MORNING
            in AFTERNOON_HOURS -> AFTERNOON
            in EVENING_HOURS -> EVENING
            else -> LATE_NIGHT
        }
    }
}

/** What the user's own notes show about when it gets hard. Null until there is enough to say so honestly. */
data class Pattern(val dayPart: DayPart?, val trigger: Trigger?)

/**
 * The user's private record: why they started, and the moments along the way. Sabr keeps it
 * encrypted on the phone and never shares it. The number of slips is never shown back as a score.
 */
data class Journey(val intention: String = "", val moments: List<Moment> = emptyList()) {

    val overcame: Int get() = moments.count { it.kind == MomentKind.OVERCAME }

    fun with(moment: Moment): Journey = copy(moments = (moments + moment).takeLast(MAX_MOMENTS))

    fun withIntention(text: String): Journey = copy(intention = text.trim().take(MAX_INTENTION))

    fun pattern(zone: ZoneId): Pattern = Pattern(
        dayPart = mostCommon(moments.map { DayPart.of(it.at, zone) }),
        trigger = mostCommon(moments.mapNotNull { it.trigger }),
    )

    fun encode(): String = buildString {
        append(VERSION).append('\n').append(encoder.encodeToString(intention.toByteArray()))
        moments.forEach { moment ->
            append('\n').append(moment.at.toEpochMilli()).append(' ').append(moment.kind.name)
            append(' ').append(moment.trigger?.name ?: NONE)
        }
    }

    private fun <T> mostCommon(values: List<T>): T? {
        if (values.size < MIN_FOR_PATTERN) return null
        val (value, count) = values.groupingBy { it }.eachCount().maxBy { it.value }
        return value.takeIf { count * 2 > values.size }
    }

    companion object {
        const val MAX_MOMENTS = 500
        const val MAX_INTENTION = 280
        private const val MIN_FOR_PATTERN = 4
        private const val VERSION = "sabr-journey-1"
        private const val NONE = "-"
        private const val FIELDS = 3
        private val encoder: Base64.Encoder = Base64.getEncoder()

        /** Returns null for text this version cannot read. A damaged line loses only that moment. */
        fun decode(text: String): Journey? {
            val lines = text.split('\n')
            if (lines.size < 2 || lines[0] != VERSION) return null
            val intention = runCatching { String(Base64.getDecoder().decode(lines[1])) }.getOrNull() ?: return null
            return Journey(intention, lines.drop(2).mapNotNull(::moment))
        }

        private fun moment(line: String): Moment? {
            val fields = line.split(' ')
            if (fields.size != FIELDS) return null
            val at = fields[0].toLongOrNull() ?: return null
            val kind = MomentKind.entries.firstOrNull { it.name == fields[1] } ?: return null
            return Moment(Instant.ofEpochMilli(at), kind, Trigger.entries.firstOrNull { it.name == fields[2] })
        }
    }
}
