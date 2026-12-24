package app.sabr.guard

import app.sabr.AppContainer
import app.sabr.R
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.filter.BlockReason
import app.sabr.core.filter.DnsDecision
import app.sabr.core.filter.DnsQueryDecider
import app.sabr.core.guard.WebAddress
import app.sabr.core.protection.ProtectionSettings

/** Why a page is covered. [site] can be unlocked, through the countdown, if it was blocked by mistake. */
class CoverReason(val message: Int, val site: String? = null)

/**
 * Checks the address a browser shows. This catches what the DNS filter cannot: a browser using its
 * own encrypted DNS, an explicit search, and short-video pages on otherwise allowed sites.
 */
class PageGuard(private val container: AppContainer) {

    private val decider = DnsQueryDecider(
        rules = container.filterRules::get,
        enabledCategories = { container.protection.currentProtection().settings.enabledCategories },
        allowedHosts = { container.protection.currentProtection().settings.allowedHosts },
    )

    /** Null to leave the page alone. */
    fun reasonToCover(text: String, settings: ProtectionSettings): CoverReason? {
        val address = WebAddress.parse(text)
        val guard = settings.guard
        return when {
            guard.checkBrowsers && address != null && isBlocked(address) ->
                CoverReason(R.string.page_cover_blocked, address.host)
            guard.checkBrowsers && container.guardRules.searchTerms.isExplicitSearch(WebAddress.searchIn(text)) ->
                CoverReason(R.string.page_cover_search)
            guard.hideShortVideos && address != null && container.guardRules.shortVideos.matchesAddress(address) ->
                CoverReason(R.string.page_cover_short_video)
            else -> null
        }
    }

    private fun isBlocked(address: WebAddress): Boolean {
        val decision = decider.decide(address.host, DnsRecordType.A)
        return decision is DnsDecision.Block && decision.reason in contentReasons
    }

    private companion object {
        /** A missing blocklist already blocks everything at the DNS level, with its own warning on Home. */
        val contentReasons = setOf(BlockReason.ADULT, BlockReason.BYPASS, BlockReason.SOCIAL)
    }
}
