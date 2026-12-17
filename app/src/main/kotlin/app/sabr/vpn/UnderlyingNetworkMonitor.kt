package app.sabr.vpn

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import app.sabr.core.network.NetworkConditions
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap

data class NetworkSnapshot(
    val network: Network,
    val capabilities: NetworkCapabilities? = null,
    val linkProperties: LinkProperties? = null,
) {
    val preference: Int
        get() {
            val caps = capabilities ?: return 0
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val validated = if (isValidated) VALIDATED_WEIGHT else 0
            val unmetered = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) 0 else UNMETERED_WEIGHT
            return validated + unmetered
        }

    private companion object {
        const val VALIDATED_WEIGHT = 2
        const val UNMETERED_WEIGHT = 1
    }
}

class UnderlyingNetworkMonitor(
    private val connectivity: ConnectivityManager,
    private val onChanged: (NetworkSnapshot?) -> Unit,
) {
    private val networks = ConcurrentHashMap<Network, NetworkSnapshot>()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            change(network) { it.copy(capabilities = networkCapabilities) }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
            change(network) { it.copy(linkProperties = linkProperties) }

        override fun onLost(network: Network) {
            networks.remove(network)
            onChanged(preferred())
        }
    }

    fun start() {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        connectivity.registerNetworkCallback(request, callback)
    }

    fun stop() {
        runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    fun preferred(): NetworkSnapshot? = networks.values.filter { it.linkProperties != null }.maxByOrNull { it.preference }

    private fun change(network: Network, transform: (NetworkSnapshot) -> NetworkSnapshot) {
        networks.compute(network) { _, existing -> transform(existing ?: NetworkSnapshot(network)) }
        onChanged(preferred())
    }
}

fun NetworkSnapshot?.transportName(): String {
    val capabilities = this?.capabilities ?: return "none"
    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
        else -> "other"
    }
}

fun NetworkSnapshot.conditions(): NetworkConditions {
    val properties = linkProperties
    val caps = capabilities
    return NetworkConditions(
        hasNetworkDns = properties?.dnsServers?.isNotEmpty() == true,
        isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        isCaptivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true,
        isIpv6Only = properties?.isIpv6Only() == true,
    )
}

private fun LinkProperties.isIpv6Only(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && nat64Prefix != null) return true
    return linkAddresses.isNotEmpty() && linkAddresses.none { it.address is Inet4Address }
}
