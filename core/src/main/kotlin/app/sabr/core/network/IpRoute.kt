package app.sabr.core.network

import java.net.Inet4Address
import java.net.InetAddress

data class IpRoute(val address: InetAddress, val prefixLength: Int) {
    val isIpv4: Boolean get() = address is Inet4Address

    companion object {
        private const val IPV4_BITS = 32
        private const val IPV6_BITS = 128
        private val literal = Regex("^[0-9a-fA-F:.]+$")

        fun parse(text: String): IpRoute? {
            val addressText = text.substringBefore('/').trim()
            if (!literal.matches(addressText)) return null
            val address = runCatching { InetAddress.getByName(addressText) }.getOrNull() ?: return null
            val maxBits = if (address is Inet4Address) IPV4_BITS else IPV6_BITS
            val prefix = if ('/' in text) text.substringAfter('/').trim().toIntOrNull() else maxBits
            return prefix?.takeIf { it in 1..maxBits }?.let { IpRoute(address, it) }
        }

        fun parseList(text: String): List<IpRoute> = text.lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .map { line -> requireNotNull(parse(line)) { "Invalid route: $line" } }
            .toList()
    }
}
