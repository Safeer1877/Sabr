package app.sabr.core.filter

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bounds the DNS queries waiting inside Sabr.
 *
 * Phones retry a lookup after a few seconds, so an answer that arrives later than that is
 * wasted work, and a backlog of them keeps the internet "broken" after the network returns.
 * The gate admits at most [capacity] queries at once (newer ones are dropped and the client
 * retries) and reports a query as stale once it has waited [maxAgeMillis]; stale queries are
 * dropped unanswered, never forwarded. Dropping never lets a name through unfiltered.
 */
class QueryGate(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS,
    private val elapsedMillis: () -> Long,
) {
    private val waiting = AtomicInteger()

    val waitingCount: Int get() = waiting.get()

    fun tryAdmit(): Ticket? {
        while (true) {
            val current = waiting.get()
            if (current >= capacity) return null
            if (waiting.compareAndSet(current, current + 1)) return Ticket(elapsedMillis())
        }
    }

    fun isStale(ticket: Ticket): Boolean = elapsedMillis() - ticket.admittedAtMillis > maxAgeMillis

    fun release(ticket: Ticket) {
        if (ticket.markReleased()) waiting.decrementAndGet()
    }

    class Ticket internal constructor(val admittedAtMillis: Long) {
        private val released = AtomicBoolean(false)

        internal fun markReleased(): Boolean = released.compareAndSet(false, true)
    }

    companion object {
        const val DEFAULT_CAPACITY = 256
        const val DEFAULT_MAX_AGE_MILLIS = 5_000L
    }
}
