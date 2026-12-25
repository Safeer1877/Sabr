package app.sabr.core.touch

import org.junit.Assert.assertTrue
import org.junit.Test

class FeelingsTest {

    private val short = with(Feelings) {
        listOf(tap, turnedOn, turnedOff, place, word, ayah, page, kept, letGo, decided, roundDone, milestone, qiblaFound) +
            listOf(0f, 0.6f, 1.6f, 9f).map(::drop) + (0..40).map { bead(it, 33) } +
            listOf(-1f, 0f, 1f, 2f).map(::qiblaNear)
    }

    @Test
    fun `every strength can be played`() = (short + Feelings.breathIn + Feelings.breathOut).filterIsInstance<List<*>>()
        .flatten().filterIsInstance<Pulse>()
        .forEach { assertTrue("$it", it.strength in 0f..1f && it.after >= 0) }

    @Test
    fun `nothing that is touched goes on longer than a moment`() =
        short.forEach { feeling -> assertTrue("$feeling", feeling.sumOf { it.after } <= LONGEST) }

    @Test
    fun `beads grow firmer towards the end of the round`() {
        val strengths = (1..33).map { Feelings.bead(it, 33).single().strength }
        assertTrue(strengths.zipWithNext().all { (before, after) -> after > before })
    }

    @Test
    fun `the breath can be felt for as long as it takes`() {
        assertTrue(Feelings.breathIn.sumOf { it.after } in 3_500..4_000)
        assertTrue(Feelings.breathOut.sumOf { it.after } in 5_400..6_000)
    }

    private companion object {
        const val LONGEST = 500
    }
}
