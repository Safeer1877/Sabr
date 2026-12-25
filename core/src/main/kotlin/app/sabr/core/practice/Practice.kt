package app.sabr.core.practice

import app.sabr.core.journey.DayPart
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
    /** Al-Kahf was opened, which is read on Fridays. */
    val openedKahf: Boolean = false,
) {
    val dhikrCount: Int get() = dhikr.values.sum()

    internal fun joined(other: PracticeDay): PracticeDay = PracticeDay(
        day = day,
        dhikr = (dhikr.keys + other.dhikr.keys).associateWith { maxOf(dhikr[it] ?: 0, other.dhikr[it] ?: 0) },
        dhikrSeconds = maxOf(dhikrSeconds, other.dhikrSeconds),
        ayahs = maxOf(ayahs, other.ayahs),
        hadMorning = hadMorning || other.hadMorning,
        hadEvening = hadEvening || other.hadEvening,
        hadMoment = hadMoment || other.hadMoment,
        pages = maxOf(pages, other.pages),
        openedKahf = openedKahf || other.openedKahf,
    )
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
    /** What the days that are no longer in [days] added up to. */
    val past: Past = Past(),
    val habits: Habits = Habits(),
) {
    fun on(day: Long): PracticeDay = days[day] ?: PracticeDay(day)

    fun visit(day: Long): Practice {
        val awake = copy(habits = habits.wake(day))
        return if (day in days) awake else awake.change(day) { this }
    }

    fun change(day: Long, edit: PracticeDay.() -> PracticeDay): Practice {
        val sorted = (days + (day to on(day).edit())).toSortedMap().values
        val old = sorted.take((sorted.size - MAX_DAYS).coerceAtLeast(0))
        return copy(days = sorted.drop(old.size).associateBy { it.day }, past = old.fold(past, Past::with))
    }

    /** Adds [times] of one remembrance, and the seconds since the bead before it unless that was a rest. */
    fun count(day: Long, key: String, times: Int = 1, seconds: Int = 0): Practice = change(day) {
        copy(
            dhikr = dhikr + (key to (dhikr[key] ?: 0) + times),
            dhikrSeconds = dhikrSeconds + if (seconds in 0..LONGEST_BREATH) seconds else 0,
        )
    }

    fun totalOf(key: String): Int = (past.dhikr[key] ?: 0) + days.values.sumOf { it.dhikr[key] ?: 0 }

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

    /** This record and [other] as one, such as after a change of phones. A day that both know counts once. */
    fun joined(other: Practice): Practice {
        val longer = if (other.past.days > past.days) other else this
        // What the longer past covers is not counted a second time.
        val from = if (longer.past.days == 0) Long.MIN_VALUE else longer.days.keys.minOrNull() ?: Long.MIN_VALUE
        val all = (days.keys + other.days.keys).filter { it >= from }.sorted().map { on(it).joined(other.on(it)) }
        val old = all.take((all.size - MAX_DAYS).coerceAtLeast(0))
        val isFurther = rounds > other.rounds || rounds == other.rounds && pages.size >= other.pages.size
        val reading = if (isFurther) this else other
        return copy(
            days = all.drop(old.size).associateBy { it.day },
            past = old.fold(longer.past, Past::with),
            saved = (other.saved + saved).distinctBy { it.kind to it.id }.sortedBy { it.atMillis }.takeLast(MAX_SAVED),
            pages = if (rounds == other.rounds) pages + other.pages else reading.pages,
            rounds = reading.rounds,
            lastAyah = if (lastAyah > 0) lastAyah else other.lastAyah,
            lastWord = if (lastAyah > 0) lastWord else other.lastWord,
            pageGoal = if (pageGoal > 0) pageGoal else other.pageGoal,
            beads = if (beads == BeadPlace()) other.beads else beads,
            habits = if (habits == Habits()) other.habits else habits,
        )
    }

    fun encode(): String = buildString {
        append(VERSION).append('\n')
        append("R $lastAyah $rounds ").append(pages.hex()).append(" $lastWord $pageGoal\n")
        append("B ${beads.remembrance} ${beads.count} ${if (beads.isOwn) 1 else 0}\n")
        past.since?.let {
            append("P $it ${past.days} ${past.pages} ${past.ayahs} ${past.dhikrSeconds} ${past.dhikr.text()}\n")
        }
        habits.weights.forEach { (key, weight) -> append("N ${key.first.name} ${key.second.name} $weight\n") }
        habits.offers.forEach { (step, offer) -> append("O ${step.name} ${offer.part.name} ${offer.day}\n") }
        habits.taken.forEach { (step, day) -> append("T ${step.name} $day\n") }
        if (habits.day > 0) append("Z ${habits.day}\n")
        days.values.forEach { day ->
            val flags = listOf(day.hadMorning, day.hadEvening, day.hadMoment, day.openedKahf).joinToString("") {
                if (it) "1" else "0"
            }
            append("D ${day.day} $flags ${day.dhikrSeconds} ${day.ayahs} ")
            append(day.dhikr.text())
            append(" ${day.pages}\n")
        }
        saved.forEach { append("S ${it.kind.name} ${it.id} ${it.atMillis}\n") }
    }

    private fun Map<String, Int>.text(): String =
        entries.joinToString(",") { "${it.key}=${it.value}" }.ifEmpty { NONE }

    private fun Set<Int>.hex(): String {
        val bits = BitSet().apply { this@hex.forEach(::set) }
        return bits.toByteArray().joinToString("") { "%02x".format(it) }.ifEmpty { NONE }
    }

    companion object {
        private const val VERSION = "sabr-practice-1"
        private const val NONE = "-"
        const val MAX_DAYS = 1_100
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
            "P" -> copy(
                past = Past(
                    since = fields[1].toLong(),
                    days = fields[2].toInt(),
                    pages = fields[3].toInt(),
                    ayahs = fields[4].toInt(),
                    dhikrSeconds = fields[5].toInt(),
                    dhikr = dhikr(fields[6]),
                ),
            )
            "N" -> {
                val key = Step.valueOf(fields[1]) to DayPart.valueOf(fields[2])
                val weight = fields[3].toFloat().coerceIn(-Habits.STRONGEST, Habits.STRONGEST)
                copy(habits = habits.copy(weights = habits.weights + (key to weight)))
            }
            "O" -> {
                val offer = Step.valueOf(fields[1]) to Offer(DayPart.valueOf(fields[2]), fields[3].toLong())
                copy(habits = habits.copy(offers = habits.offers + offer))
            }
            "T" -> copy(habits = habits.copy(taken = habits.taken + (Step.valueOf(fields[1]) to fields[2].toLong())))
            "Z" -> copy(habits = habits.copy(day = fields[1].toLong()))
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
                    openedKahf = fields[2].getOrNull(3) == '1',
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
