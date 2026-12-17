package app.sabr.core.dns

object DnsRecordType {
    const val A = 1
    const val CNAME = 5
    const val SOA = 6
    const val AAAA = 28
    const val SVCB = 64
    const val HTTPS = 65
}

object DnsResponseCode {
    const val NO_ERROR = 0
    const val SERVER_FAILURE = 2
    const val NAME_ERROR = 3
}

class DnsQuery internal constructor(
    val id: Int,
    val flags: Int,
    val name: String,
    val type: Int,
    private val message: ByteArray,
    private val questionEnd: Int,
) {
    val bytes: ByteArray get() = message.copyOf()

    internal fun questionSection(): ByteArray = message.copyOfRange(DnsWire.HEADER_LENGTH, questionEnd)
}

data class AddressAnswer(val addresses: List<ByteArray>, val ttlSeconds: Long)

internal object DnsWire {
    const val HEADER_LENGTH = 12
    const val FLAG_RESPONSE = 0x8000
    const val FLAG_RECURSION_DESIRED = 0x0100
    const val FLAG_RECURSION_AVAILABLE = 0x0080
    const val OPCODE_MASK = 0x7800
    const val RESPONSE_CODE_MASK = 0x000F
    const val CLASS_INTERNET = 1
    const val POINTER_MASK = 0xC0
    const val POINTER_OFFSET_MASK = 0x3FFF
    const val QUESTION_NAME_POINTER = 0xC00C
    const val MAX_POINTER_JUMPS = 32
    const val MAX_NAME_LENGTH = 255
    const val FIXED_RECORD_FIELDS = 10
    const val QUESTION_FIXED_FIELDS = 4
    const val BYTE_MASK = 0xFF
    const val BITS_PER_BYTE = 8
    const val SHORT_LENGTH = 2
    const val INT_LENGTH = 4
    const val IPV4_LENGTH = 4
    const val IPV6_LENGTH = 16
    const val QUESTION_COUNT_OFFSET = 4
    const val ANSWER_COUNT_OFFSET = 6
    const val AUTHORITY_COUNT_OFFSET = 8
    const val ADDITIONAL_COUNT_OFFSET = 10
    const val UNSIGNED_INT_MASK = 0xFFFFFFFFL

    fun readUnsignedShort(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and BYTE_MASK) shl BITS_PER_BYTE) or (bytes[offset + 1].toInt() and BYTE_MASK)

    fun readUnsignedInt(bytes: ByteArray, offset: Int): Long =
        (
            (readUnsignedShort(bytes, offset).toLong() shl (BITS_PER_BYTE * SHORT_LENGTH)) or
                readUnsignedShort(bytes, offset + SHORT_LENGTH).toLong()
            ) and UNSIGNED_INT_MASK
}
