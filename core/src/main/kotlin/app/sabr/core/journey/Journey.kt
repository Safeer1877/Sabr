package app.sabr.core.journey

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64

enum class MomentKind {
    /** An urge the user sat through and let pass. */
    OVERCAME,

    /** A slip the user chose to note, to learn from it. */
    SLIPPED,

    /** The user waited through the countdown and turned focus off, or loosened it. */
    LOOSENED,
}

/** What was going on. */
enum class Trigger {
    ALONE,
    TIRED,
    BORED,
    STRESSED,
    SAD,
    SCROLLING,

    /** Not a feeling: a site or an app the user needs does not open. */
    NEEDS_SITE,
    ;

    companion object {
        val feelings: List<Trigger> = entries - NEEDS_SITE
    }
}

/** How a day felt, from heavy to light. */
enum class Mood { HEAVY, LOW, CALM, GOOD, LIGHT }

/** One page of the diary. */
data class Entry(val at: Instant, val mood: Mood, val text: String)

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
data class Journey(
    val intention: String = "",
    val moments: List<Moment> = emptyList(),
    /** The oldest first. */
    val entries: List<Entry> = emptyList(),
    /** Whether the diary only opens with the phone's own lock. */
    val isLocked: Boolean = false,
) {

    val overcame: Int get() = moments.count { it.kind == MomentKind.OVERCAME }

    fun with(moment: Moment): Journey = copy(moments = (moments + moment).takeLast(MAX_MOMENTS))

    fun withIntention(text: String): Journey = copy(intention = text.trim().take(MAX_INTENTION))

    /** Adds a page, or replaces the one that was written at the same moment. */
    fun write(entry: Entry): Journey {
        val kept = entries.filterNot { it.at == entry.at } + entry.copy(text = entry.text.trim().take(MAX_ENTRY))
        return copy(entries = kept.sortedBy { it.at }.takeLast(MAX_ENTRIES))
    }

    fun remove(entry: Entry): Journey = copy(entries = entries - entry)

    /** A page from exactly a year, some months or a week ago, to look back on. */
    fun memory(today: LocalDate, zone: ZoneId): Entry? {
        val byDay = entries.filter { it.text.isNotEmpty() }.associateBy { it.at.atZone(zone).toLocalDate() }
        val days =
            listOf(today.minusYears(1), today.minusMonths(MONTHS_BACK), today.minusMonths(1), today.minusWeeks(1))
        return days.firstNotNullOfOrNull(byDay::get)
    }

    /** Only what was noted lately counts. People change, and nobody should be held to how they were. */
    fun pattern(zone: ZoneId, now: Instant = Instant.now()): Pattern {
        val lately = now - LATELY
        val hard = moments.filter { it.trigger != Trigger.NEEDS_SITE && it.at.isAfter(lately) }
        return Pattern(
            dayPart = mostCommon(hard.map { DayPart.of(it.at, zone) }),
            trigger = mostCommon(hard.mapNotNull { it.trigger }),
        )
    }

    /** This record and [other] as one, such as after a change of phones. A lock on either of them stays. */
    fun joined(other: Journey): Journey = Journey(
        intention = intention.ifEmpty { other.intention },
        moments = (moments + other.moments).distinctBy { Triple(it.at.toEpochMilli(), it.kind, it.trigger) }
            .sortedBy { it.at }.takeLast(MAX_MOMENTS),
        entries = (entries + other.entries).distinctBy { it.at.toEpochMilli() }.sortedBy { it.at }.takeLast(
            MAX_ENTRIES,
        ),
        isLocked = isLocked || other.isLocked,
    )

    fun encode(): String = buildString {
        append(VERSION).append('\n').append(encoder.encodeToString(intention.toByteArray()))
        moments.forEach { moment ->
            append('\n').append(moment.at.toEpochMilli()).append(' ').append(moment.kind.name)
            append(' ').append(moment.trigger?.name ?: NONE)
        }
        if (isLocked) append('\n').append(LOCKED)
        entries.forEach { entry ->
            append('\n').append(ENTRY).append(' ').append(entry.at.toEpochMilli()).append(' ').append(entry.mood.name)
            append(' ').append(encoder.encodeToString(entry.text.toByteArray()))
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
        const val MAX_ENTRY = 4_000
        private const val MAX_ENTRIES = 2_000
        private const val MONTHS_BACK = 6L
        private const val MIN_FOR_PATTERN = 4
        private val LATELY: Duration = Duration.ofDays(90)
        private const val VERSION = "sabr-journey-2"

        /** Before there was a diary. */
        private const val FIRST_VERSION = "sabr-journey-1"
        private const val ENTRY = "E"
        private const val LOCKED = "L"
        private const val NONE = "-"
        private const val FIELDS = 3
        private val encoder: Base64.Encoder = Base64.getEncoder()

        /** Returns null for text this version cannot read. A damaged line loses only that moment. */
        fun decode(text: String): Journey? {
            val lines = text.split('\n')
            if (lines.size < 2 || lines[0] !in setOf(VERSION, FIRST_VERSION)) return null
            val intention = runCatching { String(Base64.getDecoder().decode(lines[1])) }.getOrNull() ?: return null
            val (written, noted) = lines.drop(2).partition { it.startsWith("$ENTRY ") }
            return Journey(intention, noted.mapNotNull(::moment), written.mapNotNull(::entry), LOCKED in noted)
        }

        /** An empty text leaves nothing after the last space, so the fields are always four. */
        @Suppress("MagicNumber") // The places of the fields in a line.
        private fun entry(line: String): Entry? = runCatching {
            val fields = line.split(' ')
            val text = String(Base64.getDecoder().decode(fields[3]))
            Entry(Instant.ofEpochMilli(fields[1].toLong()), Mood.valueOf(fields[2]), text)
        }.getOrNull()

        private fun moment(line: String): Moment? {
            val fields = line.split(' ')
            if (fields.size != FIELDS) return null
            val at = fields[0].toLongOrNull() ?: return null
            val kind = MomentKind.entries.firstOrNull { it.name == fields[1] } ?: return null
            return Moment(Instant.ofEpochMilli(at), kind, Trigger.entries.firstOrNull { it.name == fields[2] })
        }
    }
}
