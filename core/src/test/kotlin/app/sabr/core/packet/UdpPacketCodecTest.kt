package app.sabr.core.packet

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UdpPacketCodecTest {

    private val client4 = byteArrayOf(192.toByte(), 0, 2, 1)
    private val resolver4 = byteArrayOf(192.toByte(), 0, 2, 2)
    private val client6 = ByteArray(16) { (it + 1).toByte() }
    private val resolver6 = ByteArray(16) { (it + 100).toByte() }
    private val payload = "dns-payload".toByteArray()

    private fun request(version: Int): UdpDatagram = if (version == UdpPacketCodec.IPV4) {
        UdpDatagram(version, resolver4, client4, 53, 40000, payload)
    } else {
        UdpDatagram(version, resolver6, client6, 53, 40000, payload)
    }

    @Test
    fun `ipv4 packets round trip with valid checksums`() {
        val packet = UdpPacketCodec.buildReply(request(UdpPacketCodec.IPV4), payload)
        assertEquals(0, InternetChecksum.of(packet, 0, 20))
        val parsed = UdpPacketCodec.readUdp(packet, packet.size)!!
        assertArrayEquals(client4, parsed.sourceAddress)
        assertArrayEquals(resolver4, parsed.destinationAddress)
        assertEquals(40000, parsed.sourcePort)
        assertEquals(53, parsed.destinationPort)
        assertArrayEquals(payload, parsed.payload)
        assertEquals(0, udpChecksumResidue(packet, 20, client4, resolver4))
    }

    @Test
    fun `ipv6 packets round trip with mandatory udp checksum`() {
        val packet = UdpPacketCodec.buildReply(request(UdpPacketCodec.IPV6), payload)
        val parsed = UdpPacketCodec.readUdp(packet, packet.size)!!
        assertEquals(UdpPacketCodec.IPV6, parsed.ipVersion)
        assertArrayEquals(client6, parsed.sourceAddress)
        assertArrayEquals(payload, parsed.payload)
        assertEquals(0, udpChecksumResidue(packet, 40, client6, resolver6))
    }

    @Test
    fun `rejects non udp, fragments, truncation and unknown versions`() {
        val packet = UdpPacketCodec.buildReply(request(UdpPacketCodec.IPV4), payload)
        assertNull(UdpPacketCodec.readUdp(packet, packet.size - 1))
        assertNull(UdpPacketCodec.readUdp(packet.copyOf().also { it[9] = 6 }, packet.size))
        assertNull(UdpPacketCodec.readUdp(packet.copyOf().also { it[6] = 0x20 }, packet.size))
        assertNull(UdpPacketCodec.readUdp(packet.copyOf().also { it[0] = 0x55 }, packet.size))
        assertNull(UdpPacketCodec.readUdp(ByteArray(0), 0))
    }

    @Test
    fun `checksum matches the rfc 1071 example`() {
        val words = byteArrayOf(
            0x00,
            0x01,
            0xF2.toByte(),
            0x03,
            0xF4.toByte(),
            0xF5.toByte(),
            0xF6.toByte(),
            0xF7.toByte(),
        )
        assertEquals(0x220D, InternetChecksum.of(words, 0, words.size))
    }

    private fun udpChecksumResidue(packet: ByteArray, udpStart: Int, source: ByteArray, destination: ByteArray): Int {
        val segment = packet.copyOfRange(udpStart, packet.size)
        val length = if (source.size == 4) {
            byteArrayOf((segment.size ushr 8).toByte(), segment.size.toByte())
        } else {
            byteArrayOf(0, 0, (segment.size ushr 8).toByte(), segment.size.toByte())
        }
        val pseudo = source + destination + byteArrayOf(0, 17) + length
        val all = pseudo + segment
        return InternetChecksum.of(all, 0, all.size)
    }
}
