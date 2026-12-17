package app.sabr.core.packet

class UdpDatagram(
    val ipVersion: Int,
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray,
    val sourcePort: Int,
    val destinationPort: Int,
    val payload: ByteArray,
)

object UdpPacketCodec {

    const val IPV4 = 4
    const val IPV6 = 6

    private const val PROTOCOL_UDP = 17
    private const val IPV4_MIN_HEADER = 20
    private const val IPV6_HEADER = 40
    private const val UDP_HEADER = 8
    private const val VERSION_SHIFT = 4
    private const val NIBBLE_MASK = 0x0F
    private const val BYTE_MASK = 0xFF
    private const val SHORT_MASK = 0xFFFF
    private const val BITS_PER_BYTE = 8
    private const val WORD_BYTES = 4
    private const val IPV4_TOTAL_LENGTH_OFFSET = 2
    private const val IPV4_FRAGMENT_OFFSET = 6
    private const val IPV4_FRAGMENT_MASK = 0x3FFF
    private const val IPV4_DONT_FRAGMENT = 0x4000
    private const val IPV4_TTL_OFFSET = 8
    private const val IPV4_PROTOCOL_OFFSET = 9
    private const val IPV4_CHECKSUM_OFFSET = 10
    private const val IPV4_SOURCE_OFFSET = 12
    private const val IPV4_DESTINATION_OFFSET = 16
    private const val IPV4_ADDRESS_LENGTH = 4
    private const val IPV4_VERSION_AND_HEADER_LENGTH = 0x45
    private const val IPV6_PAYLOAD_LENGTH_OFFSET = 4
    private const val IPV6_NEXT_HEADER_OFFSET = 6
    private const val IPV6_HOP_LIMIT_OFFSET = 7
    private const val IPV6_SOURCE_OFFSET = 8
    private const val IPV6_DESTINATION_OFFSET = 24
    private const val IPV6_ADDRESS_LENGTH = 16
    private const val IPV6_VERSION_BYTE = 0x60
    private const val UDP_LENGTH_OFFSET = 4
    private const val UDP_CHECKSUM_OFFSET = 6
    private const val DEFAULT_HOP_LIMIT = 64
    private const val CHECKSUM_ZERO_REPLACEMENT = 0xFFFF

    fun readUdp(packet: ByteArray, length: Int): UdpDatagram? {
        if (length < 1) return null
        return when ((packet[0].toInt() and BYTE_MASK) ushr VERSION_SHIFT) {
            IPV4 -> readIpv4(packet, length)
            IPV6 -> readIpv6(packet, length)
            else -> null
        }
    }

    fun buildReply(request: UdpDatagram, payload: ByteArray): ByteArray {
        val segment = udpSegment(request.destinationPort, request.sourcePort, payload)
        return when (request.ipVersion) {
            IPV4 -> buildIpv4(request.destinationAddress, request.sourceAddress, segment)
            else -> buildIpv6(request.destinationAddress, request.sourceAddress, segment)
        }
    }

    private fun readIpv4(packet: ByteArray, length: Int): UdpDatagram? {
        if (length < IPV4_MIN_HEADER) return null
        val headerLength = (packet[0].toInt() and NIBBLE_MASK) * WORD_BYTES
        val totalLength = readShort(packet, IPV4_TOTAL_LENGTH_OFFSET)
        val isFragment = readShort(packet, IPV4_FRAGMENT_OFFSET) and IPV4_FRAGMENT_MASK and IPV4_DONT_FRAGMENT.inv() != 0
        val isValid = headerLength >= IPV4_MIN_HEADER && totalLength <= length && totalLength >= headerLength + UDP_HEADER
        if (!isValid || isFragment || packet[IPV4_PROTOCOL_OFFSET].toInt() != PROTOCOL_UDP) return null
        val header = IpHeader(
            ipVersion = IPV4,
            source = packet.copyOfRange(IPV4_SOURCE_OFFSET, IPV4_SOURCE_OFFSET + IPV4_ADDRESS_LENGTH),
            destination = packet.copyOfRange(IPV4_DESTINATION_OFFSET, IPV4_DESTINATION_OFFSET + IPV4_ADDRESS_LENGTH),
            segmentStart = headerLength,
            segmentEnd = totalLength,
        )
        return readUdpSegment(packet, header)
    }

    private fun readIpv6(packet: ByteArray, length: Int): UdpDatagram? {
        if (length < IPV6_HEADER + UDP_HEADER) return null
        val end = IPV6_HEADER + readShort(packet, IPV6_PAYLOAD_LENGTH_OFFSET)
        if (end > length || packet[IPV6_NEXT_HEADER_OFFSET].toInt() != PROTOCOL_UDP) return null
        val header = IpHeader(
            ipVersion = IPV6,
            source = packet.copyOfRange(IPV6_SOURCE_OFFSET, IPV6_SOURCE_OFFSET + IPV6_ADDRESS_LENGTH),
            destination = packet.copyOfRange(IPV6_DESTINATION_OFFSET, IPV6_DESTINATION_OFFSET + IPV6_ADDRESS_LENGTH),
            segmentStart = IPV6_HEADER,
            segmentEnd = end,
        )
        return readUdpSegment(packet, header)
    }

    private fun readUdpSegment(packet: ByteArray, header: IpHeader): UdpDatagram? {
        val start = header.segmentStart
        val udpLength = readShort(packet, start + UDP_LENGTH_OFFSET)
        if (udpLength < UDP_HEADER || start + udpLength > header.segmentEnd) return null
        return UdpDatagram(
            ipVersion = header.ipVersion,
            sourceAddress = header.source,
            destinationAddress = header.destination,
            sourcePort = readShort(packet, start),
            destinationPort = readShort(packet, start + 2),
            payload = packet.copyOfRange(start + UDP_HEADER, start + udpLength),
        )
    }

    private class IpHeader(
        val ipVersion: Int,
        val source: ByteArray,
        val destination: ByteArray,
        val segmentStart: Int,
        val segmentEnd: Int,
    )

    private fun buildIpv4(source: ByteArray, destination: ByteArray, udp: ByteArray): ByteArray {
        val packet = ByteArray(IPV4_MIN_HEADER + udp.size)
        packet[0] = IPV4_VERSION_AND_HEADER_LENGTH.toByte()
        writeShort(packet, IPV4_TOTAL_LENGTH_OFFSET, packet.size)
        writeShort(packet, IPV4_FRAGMENT_OFFSET, IPV4_DONT_FRAGMENT)
        packet[IPV4_TTL_OFFSET] = DEFAULT_HOP_LIMIT.toByte()
        packet[IPV4_PROTOCOL_OFFSET] = PROTOCOL_UDP.toByte()
        source.copyInto(packet, IPV4_SOURCE_OFFSET)
        destination.copyInto(packet, IPV4_DESTINATION_OFFSET)
        writeShort(packet, IPV4_CHECKSUM_OFFSET, InternetChecksum.of(packet, 0, IPV4_MIN_HEADER))
        writeUdpChecksum(udp, source, destination)
        udp.copyInto(packet, IPV4_MIN_HEADER)
        return packet
    }

    private fun buildIpv6(source: ByteArray, destination: ByteArray, udp: ByteArray): ByteArray {
        val packet = ByteArray(IPV6_HEADER + udp.size)
        packet[0] = IPV6_VERSION_BYTE.toByte()
        writeShort(packet, IPV6_PAYLOAD_LENGTH_OFFSET, udp.size)
        packet[IPV6_NEXT_HEADER_OFFSET] = PROTOCOL_UDP.toByte()
        packet[IPV6_HOP_LIMIT_OFFSET] = DEFAULT_HOP_LIMIT.toByte()
        source.copyInto(packet, IPV6_SOURCE_OFFSET)
        destination.copyInto(packet, IPV6_DESTINATION_OFFSET)
        writeUdpChecksum(udp, source, destination)
        udp.copyInto(packet, IPV6_HEADER)
        return packet
    }

    private fun udpSegment(sourcePort: Int, destinationPort: Int, payload: ByteArray): ByteArray {
        val segment = ByteArray(UDP_HEADER + payload.size)
        writeShort(segment, 0, sourcePort)
        writeShort(segment, 2, destinationPort)
        writeShort(segment, UDP_LENGTH_OFFSET, segment.size)
        payload.copyInto(segment, UDP_HEADER)
        return segment
    }

    private fun writeUdpChecksum(segment: ByteArray, source: ByteArray, destination: ByteArray) {
        val pseudoHeader = source + destination + byteArrayOf(0, PROTOCOL_UDP.toByte()) + lengthBytes(segment.size, source.size)
        val checksum = InternetChecksum.of(pseudoHeader + segment, 0, pseudoHeader.size + segment.size)
        writeShort(segment, UDP_CHECKSUM_OFFSET, if (checksum == 0) CHECKSUM_ZERO_REPLACEMENT else checksum)
    }

    private fun lengthBytes(length: Int, addressLength: Int): ByteArray =
        if (addressLength == IPV4_ADDRESS_LENGTH) {
            byteArrayOf((length ushr BITS_PER_BYTE).toByte(), length.toByte())
        } else {
            byteArrayOf(0, 0, (length ushr BITS_PER_BYTE).toByte(), length.toByte())
        }

    private fun readShort(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and BYTE_MASK) shl BITS_PER_BYTE) or (bytes[offset + 1].toInt() and BYTE_MASK)

    private fun writeShort(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr BITS_PER_BYTE and BYTE_MASK).toByte()
        bytes[offset + 1] = (value and SHORT_MASK and BYTE_MASK).toByte()
    }
}

object InternetChecksum {
    private const val BYTE_MASK = 0xFF
    private const val SHORT_MASK = 0xFFFF
    private const val BITS_PER_BYTE = 8
    private const val CARRY_SHIFT = 16

    fun of(bytes: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var index = offset
        val end = offset + length
        while (index + 1 < end) {
            sum += ((bytes[index].toInt() and BYTE_MASK) shl BITS_PER_BYTE) or (bytes[index + 1].toInt() and BYTE_MASK)
            index += 2
        }
        if (index < end) sum += (bytes[index].toInt() and BYTE_MASK) shl BITS_PER_BYTE
        while (sum ushr CARRY_SHIFT != 0L) sum = (sum and SHORT_MASK.toLong()) + (sum ushr CARRY_SHIFT)
        return sum.toInt().inv() and SHORT_MASK
    }
}
