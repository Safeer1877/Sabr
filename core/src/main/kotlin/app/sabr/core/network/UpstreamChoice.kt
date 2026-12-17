package app.sabr.core.network

enum class Upstream { NETWORK, FAMILY }

data class NetworkConditions(
    val hasNetworkDns: Boolean,
    val isValidated: Boolean,
    val isCaptivePortal: Boolean,
    val isIpv6Only: Boolean,
)

object UpstreamChoice {

    fun choose(wantsFamilyFilter: Boolean, conditions: NetworkConditions?): Upstream {
        if (conditions == null || !conditions.hasNetworkDns) return Upstream.FAMILY
        val familyIsReachable = conditions.isValidated && !conditions.isCaptivePortal && !conditions.isIpv6Only
        return if (wantsFamilyFilter && familyIsReachable) Upstream.FAMILY else Upstream.NETWORK
    }
}
