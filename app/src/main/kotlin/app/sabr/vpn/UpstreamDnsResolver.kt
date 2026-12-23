package app.sabr.vpn

import android.net.Network
import app.sabr.core.filter.UpstreamExchange
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer

data class UpstreamServers(val network: Network?, val addresses: List<InetAddress>)

class UpstreamDnsResolver(
    private val servers: () -> UpstreamServers,
    private val protect: (DatagramSocket) -> Boolean,
    private val protectTcp: (Socket) -> Boolean,
) : UpstreamExchange {

    override fun exchange(message: ByteArray): ByteArray? {
        val target = servers()
        return target.addresses.asSequence()
            .take(MAX_SERVERS_TRIED)
            .mapNotNull { address ->
                query(
                    target.network,
                    address,
                    message,
                )?.let { whole(it, target.network, address, message) }
            }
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

    /**
     * A large answer arrives cut short with a "truncated" flag, and the asker is meant to try again
     * over TCP. Sabr's own address only speaks UDP, so Sabr does that itself and passes on the whole
     * answer. If TCP fails too, the short answer is still better than none.
     */
    private fun whole(answer: ByteArray, network: Network?, address: InetAddress, message: ByteArray): ByteArray =
        if (isTruncated(answer)) queryOverTcp(network, address, message) ?: answer else answer

    private fun isTruncated(answer: ByteArray): Boolean =
        answer.size > FLAGS_OFFSET && answer[FLAGS_OFFSET].toInt() and TRUNCATED_FLAG != 0

    private fun queryOverTcp(network: Network?, address: InetAddress, message: ByteArray): ByteArray? = runCatching {
        Socket().use { socket ->
            // Binding first creates the socket, which must exist before Android can protect it.
            socket.bind(null)
            check(protectTcp(socket)) { "Socket could not be protected" }
            network?.bindSocket(socket)
            socket.soTimeout = TIMEOUT_MILLIS
            socket.connect(InetSocketAddress(address, DNS_PORT), TIMEOUT_MILLIS)
            DataOutputStream(socket.getOutputStream()).run {
                write(
                    ByteBuffer.allocate(
                        Short.SIZE_BYTES + message.size,
                    ).putShort(message.size.toShort()).put(message).array(),
                )
                flush()
            }
            val input = DataInputStream(socket.getInputStream())
            val length = input.readUnsignedShort()
            if (length > MAX_TCP_RESPONSE_BYTES) null else ByteArray(length).also(input::readFully)
        }
    }.getOrNull()

    companion object {
        const val DNS_PORT = 53
        private const val TIMEOUT_MILLIS = 2_000
        private const val MAX_RESPONSE_BYTES = 4_096

        /** Android's own resolver reads answers of up to 8 KiB. */
        private const val MAX_TCP_RESPONSE_BYTES = 8_192
        private const val FLAGS_OFFSET = 2
        private const val TRUNCATED_FLAG = 0x02
        private const val MAX_SERVERS_TRIED = 3
    }
}
