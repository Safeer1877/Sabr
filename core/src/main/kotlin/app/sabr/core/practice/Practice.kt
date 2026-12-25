package app.sabr.core.practice

import java.util.BitSet

/** The good of one day. [day] counts from 1 January 1970 in the user's own time zone. */
data class PracticeDay(
    val day: Long,
    /** How often each remembrance was said, by its key. */
    val dhikr: Map<String, Int> = emptyMap(),
    val dhikrSeconds: Int = 0,
    val ayahs: Int = 0,
    val hadMorning: Boolean = false,
    val hadEvening: Boolean = false,
    /** The short daily moment was seen to its end. */
    val hadMoment: Boolean = false,
    /** Pages of the Qur'an that were read to their end. */
    val pages: Int = 0,
) {
    val dhikrCount: Int get() = dhikr.values.sum()
}

enum class SavedKind { AYAH, HADITH }

/**
 * Where the user is on the string of beads. [isOwn] says that they chose this remembrance and stay with
 * it; otherwise the three that are said after the prayer follow each other.
 */
data class BeadPlace(val remembrance: Int = 0, val count: Int = 0, val isOwn: Boolean = false) {

    val isRoundDone: Boolean get() = count == ROUND

    fun next(): BeadPlace = when {
        !isRoundDone -> copy(count = count + 1)
        isOwn -> copy(count = 1)
        else -> copy(remembrance = (remembrance + 1) % AFTER_PRAYER, count = 1)
    }

    companion object {
        const val ROUND = 33

        /** SubhanAllah, alhamdulillah and Allahu akbar, 33 times each (Muslim 597). */
        const val AFTER_PRAYER = 3
    }
}

/** Something the user kept for later. [id] is the number of the ayah, or of the hadith at its source. */
data class Saved(val kind: SavedKind, val id: Int, val atMillis: Long)

/**
 * What the user did with Sabr that is good: days they came by, dhikr, and how far they are in the
 * Qur'an. It is there to encourage. It is never compared with anyone and never taken away, and it has
 * no part in protection.
 */
data class Practice(
    val days: Map<Long, PracticeDay> = emptyMap(),
    val saved: List<Saved> = emptyList(),
    /** Pages of the Qur'an read in the round that is under way, from 1. */
    val pages: Set<Int> = emptySet(),
    /** How often the whole Qur'an has been read. */
    val rounds: Int = 0,
    /** The ayah where the user stopped, from 1, or 0 before the first. */
    val lastAyah: Int = 0,
    /** How many words of [lastAyah] were read. */
    val lastWord: Int = 0,
    /** Pages of the Qur'an the user wants to read each day, or 0 for no goal. */
    val pageGoal: Int = 0,
    val beads: BeadPlace = BeadPlace(),
) {
    fun on(day: Long): PracticeDay = days[day] ?: PracticeDay(day)

    fun visit(day: Long): Practice = if (day in days) this else change(day) { this }

    fun change(day: Long, edit: PracticeDay.() -> PracticeDay): Practice =
        copy(
            days = (days + (day to on(day).edit())).entries.sortedBy { it.key }.takeLast(
                MAX_DAYS,
            ).associate { it.toPair() },
        )

    /** Adds [times] of one remembrance, and the seconds since the bead before it unless that was a rest. */
    fun count(day: Long, key: String, times: Int = 1, seconds: Int = 0): Practice = change(day) {
        copy(
            dhikr = dhikr + (key to (dhikr[key] ?: 0) + times),
            dhikrSeconds = dhikrSeconds + if (seconds in 0..LONGEST_BREATH) seconds else 0,
        )
    }

    fun totalOf(key: String): Int = days.values.sumOf { it.dhikr[key] ?: 0 }

    /**
     * Days in a row that the user came by, up to [today]. One missed day in seven does not end it:
     * coming back is worth more than never having been away.
     */
    fun visitsInARow(today: Long): Int {
        var day = if (today in days) today else today - 1
        var visits = 0
        var sinceGap = DAYS_PER_WEEK
        while (true) {
            when {
                day in days -> {
                    visits++
                    sinceGap++
                }
                visits > 0 && sinceGap >= DAYS_PER_WEEK - 1 && day - 1 in days -> sinceGap = 0
                else -> return visits
            }
            day--
        }
    }

    /** For each of the seven days up to and with [today], whether the user came by. */
    fun week(today: Long): List<Boolean> = (today - DAYS_PER_WEEK + 1..today).map { it in days }

    fun isSaved(kind: SavedKind, id: Int): Boolean = saved.any { it.kind == kind && it.id == id }

    fun toggleSaved(kind: SavedKind, id: Int, atMillis: Long): Practice =
        if (isSaved(kind, id)) {
            copy(saved = saved.filterNot { it.kind == kind && it.id == id })
        } else {
            copy(saved = (saved + Saved(kind, id, atMillis)).takeLast(MAX_SAVED))
        }

    /** Marks [page] of [ofPages] as read. After the last one a new round begins, and the old one is counted. */
    fun readPage(page: Int, ofPages: Int): Practice {
        val read = pages + page
        return if (read.size >= ofPages) copy(pages = emptySet(), rounds = rounds + 1) else copy(pages = read)
    }

    fun encode(): String = buildString {
        append(VERSION).append('\n')
        append("R $lastAyah $rounds ").append(pages.hex()).append(" $lastWord $pageGoal\n")
        append("B ${beads.remembrance} ${beads.count} ${if (beads.isOwn) 1 else 0}\n")
        days.values.forEach { day ->
            val flags = listOf(day.hadMorning, day.hadEvening, day.hadMoment).joinToString("") { if (it) "1" else "0" }
            append("D ${day.day} $flags ${day.dhikrSeconds} ${day.ayahs} ")
            append(day.dhikr.entries.joinToString(",") { "${it.key}=${it.value}" }.ifEmpty { NONE })
            append(" ${day.pages}\n")
        }
        saved.forEach { append("S ${it.kind.name} ${it.id} ${it.atMillis}\n") }
    }

    private fun Set<Int>.hex(): String {
        val bits = BitSet().apply { this@hex.forEach(::set) }
        return bits.toByteArray().joinToString("") { "%02x".format(it) }.ifEmpty { NONE }
    }

    companion object {
        private const val VERSION = "sabr-practice-1"
        private const val NONE = "-"
        private const val MAX_DAYS = 1_100
        private const val MAX_SAVED = 1_000
        private const val LONGEST_BREATH = 60
        private const val DAYS_PER_WEEK = 7
        private const val HEX = 16
        private val keyPattern = Regex("[a-z]+")

        /** The name under which a remembrance is counted, from how it is written in Latin letters. */
        fun key(transliteration: String): String = transliteration.lowercase().filter { it in 'a'..'z' }

        /** Returns null for text this version cannot read. A damaged line loses only what it held. */
        fun decode(text: String): Practice? {
            val lines = text.lines()
            if (lines.firstOrNull() != VERSION) return null
            return lines.drop(1).filter { it.isNotEmpty() }.fold(Practice()) { practice, line ->
                runCatching { practice.with(line.split(' ')) }.getOrDefault(practice)
            }
        }

        @Suppress("MagicNumber") // The places of the fields in a line.
        private fun Practice.with(fields: List<String>): Practice = when (fields[0]) {
            // What stands at the end of a line came later, and is missing in what an older Sabr wrote.
            "R" -> copy(
                lastAyah = fields[1].toInt(),
                rounds = fields[2].toInt(),
                pages = pages(fields[3]),
                lastWord = fields.getOrNull(4)?.toInt() ?: 0,
                pageGoal = fields.getOrNull(5)?.toInt() ?: 0,
            )
            "B" -> copy(beads = BeadPlace(fields[1].toInt(), fields[2].toInt(), fields[3] == "1"))
            "S" -> copy(saved = saved + Saved(SavedKind.valueOf(fields[1]), fields[2].toInt(), fields[3].toLong()))
            "D" -> {
                val day = PracticeDay(
                    day = fields[1].toLong(),
                    dhikr = dhikr(fields[5]),
                    dhikrSeconds = fields[3].toInt(),
                    ayahs = fields[4].toInt(),
                    hadMorning = fields[2][0] == '1',
                    hadEvening = fields[2][1] == '1',
                    hadMoment = fields[2][2] == '1',
                    pages = fields.getOrNull(6)?.toInt() ?: 0,
                )
                copy(days = days + (day.day to day))
            }
            else -> this
        }

        private fun dhikr(text: String): Map<String, Int> = if (text == NONE) {
            emptyMap()
        } else {
            text.split(',').associate { it.substringBefore('=') to it.substringAfter('=').toInt() }
                .filterKeys(keyPattern::matches)
        }

        private fun pages(hex: String): Set<Int> {
            if (hex == NONE) return emptySet()
            val bits = BitSet.valueOf(hex.chunked(2).map { it.toInt(HEX).toByte() }.toByteArray())
            return bits.stream().toArray().toSet()
        }
    }
}
