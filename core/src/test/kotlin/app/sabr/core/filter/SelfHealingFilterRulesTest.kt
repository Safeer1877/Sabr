package app.sabr.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfHealingFilterRulesTest {

    private var now = 0L
    private var failuresLeft = 0
    private var loads = 0
    private val ready = FilterTestFixtures.readyRules()
    private val rules = SelfHealingFilterRules(
        load = {
            loads++
            if (failuresLeft-- > 0) FilterRules.Unavailable else ready
        },
        elapsedMillis = { now },
        retryDelaysMillis = listOf(1_000L, 5_000L),
    )

    @Test
    fun `a failed load blocks everything and heals after the backoff`() {
        failuresLeft = 1
        assertEquals(FilterRules.Unavailable, rules.get())
        val decider = DnsQueryDecider(rules::get, { emptySet() })
        assertEquals(DnsDecision.Block(BlockReason.FILTER_UNAVAILABLE), decider.decide("wikipedia.org", 1))
        now = 999
        assertEquals(FilterRules.Unavailable, rules.get())
        assertEquals(1, loads)
        now = 1_000
        assertSame(ready, rules.get())
        assertEquals(DnsDecision.Forward, decider.decide("wikipedia.org", 1))
    }

    @Test
    fun `backoff grows and then stays at the last delay`() {
        failuresLeft = 10
        rules.get()
        now = 1_000
        rules.get()
        now = 5_999
        rules.get()
        assertEquals(2, loads)
        now = 6_000
        rules.get()
        now = 11_000
        rules.get()
        assertEquals(4, loads)
    }

    @Test
    fun `retry soon skips the remaining wait`() {
        failuresLeft = 1
        rules.get()
        rules.retrySoon()
        assertSame(ready, rules.get())
    }

    @Test
    fun `ready rules are loaded once and announced once`() {
        var announcements = 0
        rules.onBecameReady = { announcements++ }
        assertFalse(rules.isReady)
        repeat(5) { rules.get() }
        assertTrue(rules.isReady)
        assertEquals(1, loads)
        assertEquals(1, announcements)
    }

    @Test
    fun `a loader that throws counts as unavailable`() {
        val throwing = SelfHealingFilterRules(load = { error("disk") }, elapsedMillis = { now })
        assertEquals(FilterRules.Unavailable, throwing.get())
    }
}
