package app.sabr.core.blocklist

import app.sabr.core.dns.DomainName

fun interface DomainMatcher {
    fun matches(domain: DomainName): Boolean
}

class GolombDomainMatcher(private val set: GolombCodedSet) : DomainMatcher {
    override fun matches(domain: DomainName): Boolean = domain.selfAndParents().any(set::containsDomain)
}

class ExactSuffixMatcher(domains: Collection<String>) : DomainMatcher {
    private val entries: Set<String> = domains.mapNotNull { DomainName.parse(it)?.value }.toHashSet()

    override fun matches(domain: DomainName): Boolean = domain.selfAndParents().any(entries::contains)
}
