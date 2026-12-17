package app.sabr.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class QueryGateTest {

    private var now = 0L
    private val gate = QueryGate(capacity = 3, maxAgeMillis = 5_000, elapsedMillis = { now })

    @Test
    fun `admits up to capacity and then drops new queries`() {
        val tickets = List(3) { gate.tryAdmit() }
        tickets.forEach(::assertNotNull)
        assertNull(gate.tryAdmit())
        gate.release(tickets[0]!!)
        assertNotNull(gate.tryAdmit())
    }

    @Test
    fun `a query becomes stale after the maximum age`() {
        val ticket = gate.tryAdmit()!!
        now = 5_000
        assertFalse(gate.isStale(ticket))
        now = 5_001
        assertTrue(gate.isStale(ticket))
    }

    @Test
    fun `releasing twice frees only one slot`() {
        val ticket = gate.tryAdmit()!!
        gate.release(ticket)
        gate.release(ticket)
        assertEquals(0, gate.waitingCount)
    }

    @Test
    fun `concurrent admits never exceed capacity and every release is counted`() {
        val big = QueryGate(capacity = 64, elapsedMillis = { 0 })
        val pool = Executors.newFixedThreadPool(8)
        val done = CountDownLatch(8)
        repeat(8) {
            pool.execute {
                repeat(20_000) {
                    val ticket = big.tryAdmit()
                    assertTrue(big.waitingCount <= 64)
                    ticket?.let(big::release)
                }
                done.countDown()
            }
        }
        assertTrue(done.await(30, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(0, big.waitingCount)
    }
}
