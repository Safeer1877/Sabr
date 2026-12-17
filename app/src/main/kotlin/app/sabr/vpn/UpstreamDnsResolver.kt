package app.sabr.vpn

import android.net.Network
import app.sabr.core.filter.UpstreamExchange
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

data class UpstreamServers(val network: Network?, val addresses: List<InetAddress>)

class UpstreamDnsResolver(
    private val servers: () -> UpstreamServers,
    private val protect: (DatagramSocket) -> Boolean,
) : UpstreamExchange {

    override fun exchange(message: ByteArray): ByteArray? {
        val target = servers()
        return target.addresses.asSequence()
            .take(MAX_SERVERS_TRIED)
            .mapNotNull { address -> query(target.network, address, message) }
            .firstOrNull()
    }

    private fun query(network: Network?, address: InetAddress, message: ByteArray): ByteArray? = runCatching {
        DatagramSocket().use { socket ->
            check(protect(socket)) { "Socket could not be protected" }
            network?.bindSocket(socket)
            socket.soTimeout = TIMEOUT_MILLIS
            socket.connect(InetSocketAddress(address, DNS_PORT))
            socket.send(DatagramPacket(message, message.size))
            val buffer = ByteArray(MAX_RESPONSE_BYTES)
            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            buffer.copyOf(response.length)
        }
    }.getOrNull()

    companion object {
        const val DNS_PORT = 53
        private const val TIMEOUT_MILLIS = 4_000
        private const val MAX_RESPONSE_BYTES = 4_096
        private const val MAX_SERVERS_TRIED = 3
    }
}
