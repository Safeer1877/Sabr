package app.sabr.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class UpstreamChoiceTest {

    private val ordinary = NetworkConditions(
        hasNetworkDns = true,
        isValidated = true,
        isCaptivePortal = false,
        isIpv6Only = false,
    )

    @Test
    fun `the network resolver is used unless extra filtering is chosen`() {
        assertEquals(Upstream.NETWORK, UpstreamChoice.choose(false, ordinary))
        assertEquals(Upstream.FAMILY, UpstreamChoice.choose(true, ordinary))
    }

    @Test
    fun `captive portals and unvalidated networks use the network resolver so login pages load`() {
        assertEquals(Upstream.NETWORK, UpstreamChoice.choose(true, ordinary.copy(isCaptivePortal = true)))
        assertEquals(Upstream.NETWORK, UpstreamChoice.choose(true, ordinary.copy(isValidated = false)))
    }

    @Test
    fun `extra filtering returns by itself once the network is validated`() {
        val beforeLogin = UpstreamChoice.choose(true, ordinary.copy(isValidated = false, isCaptivePortal = true))
        val afterLogin = UpstreamChoice.choose(true, ordinary)
        assertEquals(Upstream.NETWORK, beforeLogin)
        assertEquals(Upstream.FAMILY, afterLogin)
    }

    @Test
    fun `ipv6 only networks keep the carrier resolver for DNS64`() {
        assertEquals(Upstream.NETWORK, UpstreamChoice.choose(true, ordinary.copy(isIpv6Only = true)))
    }

    @Test
    fun `without any network resolver the family resolver is the fallback`() {
        assertEquals(Upstream.FAMILY, UpstreamChoice.choose(false, null))
        assertEquals(Upstream.FAMILY, UpstreamChoice.choose(false, ordinary.copy(hasNetworkDns = false)))
    }
}
