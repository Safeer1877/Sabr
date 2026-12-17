package app.sabr.core.packet

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Adversarial input at the packet boundary: every truncation, IPv4 options, IPv6 extension
 * headers, UDP length versus IP length mismatches, stale bytes after the packet in the read
 * buffer, and seeded random mutation. The codec must never throw, and whatever it accepts must
 * lie inside the bytes the tunnel actually read.
 */
class UdpPacketAdversarialTest {

    private val client4 = byteArrayOf(10, 0, 0, 2)
    private val resolver4 = byteArrayOf(192.toByte(), 0, 2, 2)
    private val client6 = ByteArray(16) { (it + 1).toByte() }
    private val resolver6 = ByteArray(16) { (it + 100).toByte() }
    private val payload = ByteArray(29) { it.toByte() }

    private fun packet(version: Int): ByteArray {
        val request = if (version == UdpPacketCodec.IPV4) {
            UdpDatagram(version, resolver4, client4, 53, 40000, payload)
        } else {
            UdpDatagram(version, resolver6, client6, 53, 40000, payload)
        }
        return UdpPacketCodec.buildReply(request, payload)
    }

    @Test
    fun `every truncation is rejected for both ip versions`() {
        listOf(UdpPacketCodec.IPV4, UdpPacketCodec.IPV6).forEach { version ->
            val packet = packet(version)
            for (length in 0 until packet.size) {
                assertNull("v$version length $length", UdpPacketCodec.readUdp(packet, length))
            }
            assertArrayEquals(payload, UdpPacketCodec.readUdp(packet, packet.size)!!.payload)
        }
    }

    @Test
    fun `stale bytes after the packet in the read buffer are ignored`() {
        listOf(UdpPacketCodec.IPV4, UdpPacketCodec.IPV6).forEach { version ->
            val packet = packet(version)
            val buffer = packet + ByteArray(STALE_BYTES) { 0x5A }
            assertArrayEquals(payload, UdpPacketCodec.readUdp(buffer, packet.size)!!.payload)
        }
    }

    @Test
    fun `ipv4 options are skipped using the header length`() {
        val plain = packet(UdpPacketCodec.IPV4)
        val options = ByteArray(OPTION_BYTES) { 1 }
        val withOptions = plain.copyOfRange(0, IPV4_HEADER) + options + plain.copyOfRange(IPV4_HEADER, plain.size)
        withOptions[0] = (0x40 or (IPV4_HEADER + OPTION_BYTES) / 4).toByte()
        withOptions[3] = withOptions.size.toByte()
        assertArrayEquals(payload, UdpPacketCodec.readUdp(withOptions, withOptions.size)!!.payload)
        val shortHeader = plain.copyOf().also { it[0] = 0x44 }
        assertNull(UdpPacketCodec.readUdp(shortHeader, shortHeader.size))
    }

    @Test
    fun `ipv6 extension headers and fragments are dropped, not misread`() {
        val plain = packet(UdpPacketCodec.IPV6)
        listOf(HOP_BY_HOP, ROUTING, FRAGMENT, DESTINATION_OPTIONS).forEach { nextHeader ->
            val extended = plain.copyOf().also { it[IPV6_NEXT_HEADER] = nextHeader.toByte() }
            assertNull("next header $nextHeader", UdpPacketCodec.readUdp(extended, extended.size))
        }
    }

    @Test
    fun `udp length must fit inside the ip packet and shorter udp lengths trim the payload`() {
        listOf(UdpPacketCodec.IPV4 to IPV4_HEADER, UdpPacketCodec.IPV6 to IPV6_HEADER).forEach { (version, header) ->
            val packet = packet(version)
            val tooLong = packet.copyOf().also { writeShort(it, header + UDP_LENGTH, packet.size - header + 1) }
            assertNull(UdpPacketCodec.readUdp(tooLong, tooLong.size))
            val belowHeader = packet.copyOf().also { writeShort(it, header + UDP_LENGTH, UDP_HEADER - 1) }
            assertNull(UdpPacketCodec.readUdp(belowHeader, belowHeader.size))
            val shorter = packet.copyOf().also { writeShort(it, header + UDP_LENGTH, UDP_HEADER + 4) }
            assertArrayEquals(payload.copyOf(4), UdpPacketCodec.readUdp(shorter, shorter.size)!!.payload)
        }
    }

    @Test
    fun `random mutation never throws and accepted payloads stay inside the read length`() {
        val random = Random(SEED)
        val seeds = listOf(packet(UdpPacketCodec.IPV4), packet(UdpPacketCodec.IPV6))
        var accepted = 0
        repeat(MUTATIONS) {
            val original = seeds[random.nextInt(seeds.size)]
            val buffer = original.copyOf(MAX_BUFFER)
            repeat(
                random.nextInt(1, MAX_EDITS + 1),
            ) { buffer[random.nextInt(original.size)] = random.nextInt().toByte() }
            val length = if (random.nextBoolean()) original.size else random.nextInt(0, MAX_BUFFER + 1)
            val datagram = UdpPacketCodec.readUdp(buffer, length) ?: return@repeat
            accepted++
            assertTrue(datagram.payload.size <= length)
            assertNotNull(UdpPacketCodec.buildReply(datagram, datagram.payload))
        }
        assertTrue(accepted > 0)
    }

    @Test
    fun `replies are addressed back to the sender`() {
        val query = UdpPacketCodec.readUdp(packet(UdpPacketCodec.IPV4), packet(UdpPacketCodec.IPV4).size)!!
        val reply = UdpPacketCodec.readUdp(
            UdpPacketCodec.buildReply(query, payload),
            IPV4_HEADER + UDP_HEADER + payload.size,
        )!!
        assertArrayEquals(query.sourceAddress, reply.destinationAddress)
        assertArrayEquals(query.destinationAddress, reply.sourceAddress)
        assertEquals(query.sourcePort, reply.destinationPort)
        assertEquals(query.destinationPort, reply.sourcePort)
    }

    private fun writeShort(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 8).toByte()
        bytes[offset + 1] = value.toByte()
    }

    private companion object {
        const val SEED = 791
        const val MUTATIONS = 200_000
        const val MAX_EDITS = 4
        const val MAX_BUFFER = 160
        const val STALE_BYTES = 64
        const val OPTION_BYTES = 8
        const val IPV4_HEADER = 20
        const val IPV6_HEADER = 40
        const val IPV6_NEXT_HEADER = 6
        const val UDP_HEADER = 8
        const val UDP_LENGTH = 4
        const val HOP_BY_HOP = 0
        const val ROUTING = 43
        const val FRAGMENT = 44
        const val DESTINATION_OPTIONS = 60
    }
}
