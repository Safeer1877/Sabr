package app.sabr.core.filter

import app.sabr.core.blocklist.BlockCategoryFixtures
import app.sabr.core.blocklist.ExactSuffixMatcher
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.filter.Allowlist.Check
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class AllowlistTest {

    private val rules = FilterRules.Ready(
        matchers = mapOf(
            BlockCategory.ADULT to ExactSuffixMatcher(BlockCategoryFixtures.ADULT),
            BlockCategory.BYPASS to ExactSuffixMatcher(BlockCategoryFixtures.BYPASS + "web.archive.org"),
            BlockCategory.SOCIAL to ExactSuffixMatcher(BlockCategoryFixtures.SOCIAL),
        ),
        safeSearch = FilterTestFixtures.safeSearch,
        unlockableBypassHosts = setOf("web.archive.org"),
    )

    private fun decide(name: String, allowed: Set<String>, categories: Set<BlockCategory> = BlockCategory.entries.toSet()) =
        DnsQueryDecider({ rules }, { categories }, { allowed }).decide(name, DnsRecordType.A)

    @Test
    fun `typed names are normalised to one host`() {
        assertEquals(
            Check.Allowed("adult.example"),
            Allowlist.check(" https://WWW.Adult.example/path ", emptySet(), rules),
        )
        assertEquals(Check.Allowed("web.archive.org"), Allowlist.check("web.archive.org", emptySet(), rules))
    }

    @Test
    fun `invalid, single label and duplicate entries are refused`() {
        assertEquals(Check.InvalidName, Allowlist.check("not a site", emptySet(), rules))
        assertEquals(Check.InvalidName, Allowlist.check("com", emptySet(), rules))
        assertEquals(Check.InvalidName, Allowlist.check("www.com", emptySet(), rules))
        assertEquals(Check.AlreadyAllowed, Allowlist.check("adult.example", setOf("adult.example"), rules))
    }

    @Test
    fun `the list is capped`() {
        val full = List(Allowlist.MAX_ENTRIES) { "site$it.example" }.toSet()
        assertEquals(Check.TooMany, Allowlist.check("adult.example", full, rules))
    }

    @Test
    fun `safe search hosts and their safe targets can never be unlocked`() {
        assertEquals(Check.SafeSearchHost, Allowlist.check("www.google.com", emptySet(), rules))
        assertEquals(Check.SafeSearchHost, Allowlist.check("google.com", emptySet(), rules))
        assertEquals(Check.SafeSearchHost, Allowlist.check("www.youtube.com", emptySet(), rules))
        assertEquals(Check.SafeSearchHost, Allowlist.check("forcesafesearch.google.com", emptySet(), rules))
    }

    @Test
    fun `bypass hosts are refused unless curated as unlockable`() {
        assertEquals(Check.BypassHost, Allowlist.check("dns.google", emptySet(), rules))
        assertEquals(Check.BypassHost, Allowlist.check("cdn.dns.google", emptySet(), rules))
        assertEquals(Check.BypassHost, Allowlist.check("translate.goog", emptySet(), rules))
    }

    @Test
    fun `an entry unlocks only its own host and its www twin`() {
        val allowed = setOf("adult.example")
        assertEquals(DnsDecision.Forward, decide("adult.example", allowed))
        assertEquals(DnsDecision.Forward, decide("www.adult.example", allowed))
        assertEquals(DnsDecision.Block(BlockReason.ADULT), decide("video.adult.example", allowed))
        assertEquals(DnsDecision.Block(BlockReason.ADULT), decide("explicit.test", allowed))
    }

    @Test
    fun `the archive unlocks through the curated list, other bypass hosts never do`() {
        assertEquals(DnsDecision.Block(BlockReason.BYPASS), decide("web.archive.org", emptySet()))
        assertEquals(DnsDecision.Forward, decide("web.archive.org", setOf("web.archive.org")))
        assertEquals(DnsDecision.Block(BlockReason.BYPASS), decide("dns.google", setOf("dns.google")))
    }

    @Test
    fun `social entries unlock a social host`() {
        assertEquals(DnsDecision.Block(BlockReason.SOCIAL), decide("reddit.com", emptySet()))
        assertEquals(DnsDecision.Forward, decide("reddit.com", setOf("reddit.com")))
    }

    @Test
    fun `safe search still applies to an allowed host`() {
        val decision = decide("www.google.com", setOf("www.google.com", "google.com"))
        assertEquals(true, decision is DnsDecision.SafeRewrite)
    }

    @Test
    fun `an allowed alias target is not treated as blocked, others still are`() {
        val decider = DnsQueryDecider({ rules }, { emptySet() }, { setOf("adult.example") })
        assertEquals(false, decider.isBlockedAlias("adult.example"))
        assertEquals(true, decider.isBlockedAlias("cdn.adult.example"))
        assertEquals(true, decider.isBlockedAlias("dns.google"))
    }

    @Test
    fun `the curated unlockable list parses and contains only the archive`() {
        val text = File("../blocklists/curated/unlockable.txt").readText()
        assertEquals(setOf("web.archive.org"), Allowlist.parseUnlockable(text))
    }
}
