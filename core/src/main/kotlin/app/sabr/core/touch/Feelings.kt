@file:Suppress("MagicNumber") // Every number here is a strength or a moment that was chosen by feel.

package app.sabr.core.touch

/** What the phone's motor can do, from the lightest to the heaviest. */
enum class Knock {
    /** A grain of sand. */
    GRAIN,
    TICK,
    CLICK,
    THUD,

    /** Swells up quickly and leads into what follows. */
    RISE,
}

/** One [knock] of a [strength] from 0 to 1, [after] so many milliseconds from the one before it. */
data class Pulse(val knock: Knock, val strength: Float, val after: Int = 0)

/** How much of it the user wants to feel. */
enum class TouchStrength(val share: Float) { OFF(0f), GENTLE(0.5f), FULL(1f) }

/**
 * What everything in Sabr feels like. Each thing has a feeling of its own, and always the same one, so that
 * the finger learns it: a bead, a word, water, a page, a heart. The iPhone app follows the same numbers.
 */
object Feelings {
    val tap = listOf(Pulse(Knock.TICK, 0.5f))
    val turnedOn = listOf(Pulse(Knock.TICK, 0.35f), Pulse(Knock.CLICK, 0.85f, after = 55))
    val turnedOff = listOf(Pulse(Knock.CLICK, 0.5f), Pulse(Knock.TICK, 0.2f, after = 55))

    /** Another of the five places was reached, or another choice under the finger. */
    val place = listOf(Pulse(Knock.TICK, 0.6f))

    /** One word further along the line. It must never tire, however long someone reads. */
    val word = listOf(Pulse(Knock.GRAIN, 0.4f))
    val ayah = listOf(Pulse(Knock.TICK, 0.45f), Pulse(Knock.CLICK, 0.6f, after = 60))
    val page = listOf(
        Pulse(Knock.GRAIN, 0.3f),
        Pulse(Knock.GRAIN, 0.5f, after = 45),
        Pulse(Knock.CLICK, 0.6f, after = 60),
    )

    /** A heartbeat, for what is loved and kept. */
    val kept = listOf(Pulse(Knock.THUD, 0.5f), Pulse(Knock.THUD, 0.9f, after = 130))
    val letGo = listOf(Pulse(Knock.GRAIN, 0.5f))

    /** Something was truly decided: held or slid all the way. */
    val decided = listOf(Pulse(Knock.THUD, 1f), Pulse(Knock.GRAIN, 0.5f, after = 110))
    val roundDone = listOf(
        Pulse(Knock.TICK, 0.5f),
        Pulse(Knock.TICK, 0.7f, after = 80),
        Pulse(Knock.THUD, 1f, after = 90),
        Pulse(Knock.GRAIN, 0.4f, after = 160),
    )
    val milestone = listOf(
        Pulse(Knock.RISE, 0.8f),
        Pulse(Knock.THUD, 1f, after = 20),
        Pulse(Knock.CLICK, 0.6f, after = 140),
        Pulse(Knock.TICK, 0.4f, after = 140),
        Pulse(Knock.GRAIN, 0.3f, after = 140),
    )
    val qiblaFound = listOf(Pulse(Knock.THUD, 1f), Pulse(Knock.CLICK, 0.5f, after = 100))

    /** A drop on still water: where it falls, and two rings that pass under the finger. */
    fun drop(weight: Float): List<Pulse> {
        val strength = (0.3f + 0.45f * weight).coerceIn(0.2f, 1f)
        return listOf(
            Pulse(Knock.CLICK, strength),
            Pulse(Knock.GRAIN, strength * 0.7f, after = 85),
            Pulse(Knock.GRAIN, strength * 0.4f, after = 120),
        )
    }

    /** A bead slides along the string. Each is a little firmer than the last, up to the end of the round. */
    fun bead(count: Int, round: Int): List<Pulse> {
        val along = (count.toFloat() / round).coerceIn(0f, 1f)
        return listOf(Pulse(Knock.TICK, 0.4f + 0.5f * along))
    }

    /** The nearer the qibla, from 0 to 1, the firmer. */
    fun qiblaNear(nearness: Float): List<Pulse> = listOf(Pulse(Knock.TICK, 0.2f + 0.6f * nearness.coerceIn(0f, 1f)))

    /** Four seconds that swell, to breathe in with the eyes closed. */
    val breathIn = (0 until 14).map { Pulse(Knock.GRAIN, 0.12f + 0.05f * it, after = if (it == 0) 0 else 285) }

    /** Six seconds that fade away, to breathe out. */
    val breathOut = (0 until 14).map { Pulse(Knock.GRAIN, 0.72f - 0.048f * it, after = if (it == 0) 0 else 430) }
}
