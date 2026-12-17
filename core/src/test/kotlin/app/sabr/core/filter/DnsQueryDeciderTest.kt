package app.sabr.core.filter

import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DomainName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsQueryDeciderTest {

    private var rules: FilterRules = FilterTestFixtures.readyRules()
    private var categories: Set<BlockCategory> = setOf(BlockCategory.ADULT, BlockCategory.BYPASS)
    private val decider = DnsQueryDecider({ rules }, { categories })

    @Test
    fun `adult domains and their subdomains are blocked`() {
        assertEquals(DnsDecision.Block(BlockReason.ADULT), decider.decide("adult.example", DnsRecordType.A))
        assertEquals(
            DnsDecision.Block(BlockReason.ADULT),
            decider.decide("Video.CDN.Adult.Example.", DnsRecordType.AAAA),
        )
        assertEquals(DnsDecision.Block(BlockReason.ADULT), decider.decide("explicit.test", DnsRecordType.HTTPS))
    }

    @Test
    fun `lookalike and ordinary domains are forwarded`() {
        assertEquals(DnsDecision.Forward, decider.decide("notadult.example", DnsRecordType.A))
        assertEquals(DnsDecision.Forward, decider.decide("example.org", DnsRecordType.A))
    }

    @Test
    fun `bypass domains are always blocked even if not enabled`() {
        categories = emptySet()
        assertEquals(DnsDecision.Block(BlockReason.BYPASS), decider.decide("dns.google", DnsRecordType.A))
        assertEquals(DnsDecision.Block(BlockReason.BYPASS), decider.decide("use-application-dns.net", DnsRecordType.A))
        assertEquals(
            DnsDecision.Block(BlockReason.BYPASS),
            decider.decide("www-example-com.translate.goog", DnsRecordType.A),
        )
        assertEquals(DnsDecision.Block(BlockReason.ADULT), decider.decide("adult.example", DnsRecordType.A))
    }

    @Test
    fun `social apps are blocked only when the category is chosen`() {
        assertEquals(DnsDecision.Forward, decider.decide("www.reddit.com", DnsRecordType.A))
        categories = categories + BlockCategory.SOCIAL
        assertEquals(DnsDecision.Block(BlockReason.SOCIAL), decider.decide("www.reddit.com", DnsRecordType.A))
    }

    @Test
    fun `search engines are rewritten to their safe hosts`() {
        val google = DomainName.parse("forcesafesearch.google.com")!!
        assertEquals(DnsDecision.SafeRewrite(google), decider.decide("www.google.com", DnsRecordType.A))
        assertEquals(DnsDecision.SafeRewrite(google), decider.decide("WWW.GOOGLE.CO.UK", DnsRecordType.AAAA))
        assertEquals(
            DnsDecision.SafeRewrite(DomainName.parse("restrict.youtube.com")!!),
            decider.decide("m.youtube.com", DnsRecordType.A),
        )
        assertEquals(
            DnsDecision.SafeRewrite(DomainName.parse("strict.bing.com")!!),
            decider.decide("www.bing.com", DnsRecordType.A),
        )
        assertEquals(
            DnsDecision.SafeRewrite(DomainName.parse("safe.duckduckgo.com")!!),
            decider.decide("duckduckgo.com", DnsRecordType.A),
        )
    }

    @Test
    fun `https records cannot skip the safe search rewrite`() {
        assertEquals(DnsDecision.EmptyAnswer, decider.decide("www.google.com", DnsRecordType.HTTPS))
        assertEquals(DnsDecision.EmptyAnswer, decider.decide("www.youtube.com", DnsRecordType.SVCB))
    }

    @Test
    fun `safe search covers every listed google country domain`() {
        assertTrue(FilterTestFixtures.safeSearch.size > 350)
    }

    @Test
    fun `fails closed when the filter is unavailable`() {
        rules = FilterRules.Unavailable
        assertEquals(DnsDecision.Block(BlockReason.FILTER_UNAVAILABLE), decider.decide("example.org", DnsRecordType.A))
        assertTrue(decider.isBlockedAlias("example.org"))
    }

    @Test
    fun `fails closed when an enforced list is missing`() {
        rules = FilterRules.Ready(emptyMap(), FilterTestFixtures.safeSearch)
        assertEquals(DnsDecision.Block(BlockReason.ADULT), decider.decide("example.org", DnsRecordType.A))
    }

    @Test
    fun `invalid names are blocked rather than forwarded`() {
        assertEquals(DnsDecision.Block(BlockReason.INVALID_NAME), decider.decide("bad name.example", DnsRecordType.A))
        assertEquals(DnsDecision.Block(BlockReason.INVALID_NAME), decider.decide("", DnsRecordType.A))
    }
}
