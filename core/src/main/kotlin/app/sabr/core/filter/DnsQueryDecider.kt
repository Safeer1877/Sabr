package app.sabr.core.filter

import app.sabr.core.blocklist.DomainMatcher
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DomainName

enum class BlockCategory { ADULT, BYPASS, SOCIAL }

enum class BlockReason { ADULT, BYPASS, SOCIAL, INVALID_NAME, FILTER_UNAVAILABLE }

sealed interface DnsDecision {
    data object Forward : DnsDecision
    data object EmptyAnswer : DnsDecision
    data class Block(val reason: BlockReason) : DnsDecision
    data class SafeRewrite(val target: DomainName) : DnsDecision
}

sealed interface FilterRules {
    data object Unavailable : FilterRules

    class Ready(
        val matchers: Map<BlockCategory, DomainMatcher>,
        val safeSearch: SafeSearchRules,
        /** Bypass-list hosts the user may unlock through the countdown (for example web.archive.org). */
        val unlockableBypassHosts: Set<String> = emptySet(),
    ) : FilterRules
}

class DnsQueryDecider(
    private val rules: () -> FilterRules,
    private val enabledCategories: () -> Set<BlockCategory>,
    private val allowedHosts: () -> Set<String> = { emptySet() },
) {

    fun decide(name: String, type: Int): DnsDecision {
        val current = rules()
        if (current !is FilterRules.Ready) return DnsDecision.Block(BlockReason.FILTER_UNAVAILABLE)
        val domain = DomainName.parse(name) ?: return DnsDecision.Block(BlockReason.INVALID_NAME)
        blockedCategory(current, domain)?.let { return DnsDecision.Block(it.toReason()) }
        val safeTarget = current.safeSearch.safeTargetFor(domain) ?: return DnsDecision.Forward
        return when (type) {
            DnsRecordType.A, DnsRecordType.AAAA -> DnsDecision.SafeRewrite(safeTarget)
            DnsRecordType.HTTPS, DnsRecordType.SVCB -> DnsDecision.EmptyAnswer
            else -> DnsDecision.Forward
        }
    }

    fun isBlockedAlias(name: String): Boolean {
        val current = rules()
        if (current !is FilterRules.Ready) return true
        val domain = DomainName.parse(name) ?: return true
        return blockedCategory(current, domain) != null
    }

    private fun blockedCategory(rules: FilterRules.Ready, domain: DomainName): BlockCategory? {
        val active = enabledCategories() + ALWAYS_ENFORCED
        val unlocked = Allowlist.unlockedCategories(domain, allowedHosts(), rules)
        return BlockCategory.entries.firstOrNull { category ->
            category in active && category !in unlocked && rules.matchers[category]?.matches(domain) ?: true
        }
    }

    private fun BlockCategory.toReason(): BlockReason = when (this) {
        BlockCategory.ADULT -> BlockReason.ADULT
        BlockCategory.BYPASS -> BlockReason.BYPASS
        BlockCategory.SOCIAL -> BlockReason.SOCIAL
    }

    companion object {
        val ALWAYS_ENFORCED: Set<BlockCategory> = setOf(BlockCategory.ADULT, BlockCategory.BYPASS)
    }
}
