package app.sabr.core.filter

/**
 * Holds the loaded blocklists and recovers from a failed load.
 *
 * Only a [FilterRules.Ready] result is kept. After a failure, [get] answers
 * [FilterRules.Unavailable] (so every query is still blocked, invariant S1) and tries loading
 * again once the next backoff delay has passed, so a transient I/O error no longer breaks the
 * internet until the process dies (invariant L1). [retrySoon] skips the remaining wait, for
 * "Restart protection".
 */
class SelfHealingFilterRules(
    private val load: () -> FilterRules,
    private val elapsedMillis: () -> Long,
    private val retryDelaysMillis: List<Long> = DEFAULT_RETRY_DELAYS_MILLIS,
) {
    @Volatile
    private var ready: FilterRules.Ready? = null

    @Volatile
    var onBecameReady: (() -> Unit)? = null

    private var failures = 0
    private var nextAttemptAtMillis = Long.MIN_VALUE

    val isReady: Boolean get() = ready != null

    fun get(): FilterRules = ready ?: loadIfDue()

    @Synchronized
    fun retrySoon() {
        nextAttemptAtMillis = Long.MIN_VALUE
    }

    @Synchronized
    private fun loadIfDue(): FilterRules {
        ready?.let { return it }
        val now = elapsedMillis()
        if (now < nextAttemptAtMillis) return FilterRules.Unavailable
        val loaded = runCatching(load).getOrDefault(FilterRules.Unavailable)
        if (loaded is FilterRules.Ready) {
            ready = loaded
            onBecameReady?.invoke()
            return loaded
        }
        nextAttemptAtMillis = now + retryDelaysMillis[failures.coerceAtMost(retryDelaysMillis.lastIndex)]
        failures++
        return FilterRules.Unavailable
    }

    companion object {
        val DEFAULT_RETRY_DELAYS_MILLIS: List<Long> = listOf(1_000L, 2_000L, 5_000L, 10_000L, 30_000L, 60_000L)
    }
}
