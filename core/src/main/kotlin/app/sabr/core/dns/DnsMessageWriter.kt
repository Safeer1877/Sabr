package app.sabr.core.dns

import java.io.ByteArrayOutputStream
import java.security.SecureRandom

object DnsMessageWriter {

    private const val SAFE_ANSWER_TTL_CAP_SECONDS = 300L
    private const val MAX_QUERY_ID = 0xFFFF
    private val random = SecureRandom()

    fun nameError(query: DnsQuery): ByteArray = response(query, DnsResponseCode.NAME_ERROR, emptyList())

    fun serverFailure(query: DnsQuery): ByteArray = response(query, DnsResponseCode.SERVER_FAILURE, emptyList())

    fun emptyAnswer(query: DnsQuery): ByteArray = response(query, DnsResponseCode.NO_ERROR, emptyList())

    fun addressAnswer(query: DnsQuery, answer: AddressAnswer): ByteArray {
        val ttl = answer.ttlSeconds.coerceAtMost(SAFE_ANSWER_TTL_CAP_SECONDS)
        val expectedLength = if (query.type == DnsRecordType.A) DnsWire.IPV4_LENGTH else DnsWire.IPV6_LENGTH
        val records = answer.addresses.filter { it.size == expectedLength }.map { address ->
            ByteArrayOutputStream().apply {
                writeShort(DnsWire.QUESTION_NAME_POINTER)
                writeShort(query.type)
                writeShort(DnsWire.CLASS_INTERNET)
                writeInt(ttl)
                writeShort(address.size)
                write(address)
            }.toByteArray()
        }
        return response(query, DnsResponseCode.NO_ERROR, records)
    }

    fun newQuery(name: DomainName, type: Int): ByteArray = ByteArrayOutputStream().apply {
        writeShort(random.nextInt(MAX_QUERY_ID + 1))
        writeShort(DnsWire.FLAG_RECURSION_DESIRED)
        writeShort(1)
        writeShort(0)
        writeShort(0)
        writeShort(0)
        name.value.split('.').forEach { label ->
            write(label.length)
            write(label.toByteArray(Charsets.US_ASCII))
        }
        write(0)
        writeShort(type)
        writeShort(DnsWire.CLASS_INTERNET)
    }.toByteArray()

    private fun response(query: DnsQuery, responseCode: Int, answers: List<ByteArray>): ByteArray {
        val flags = DnsWire.FLAG_RESPONSE or
            (query.flags and DnsWire.OPCODE_MASK) or
            (query.flags and DnsWire.FLAG_RECURSION_DESIRED) or
            DnsWire.FLAG_RECURSION_AVAILABLE or
            (responseCode and DnsWire.RESPONSE_CODE_MASK)
        return ByteArrayOutputStream().apply {
            writeShort(query.id)
            writeShort(flags)
            writeShort(1)
            writeShort(answers.size)
            writeShort(0)
            writeShort(0)
            write(query.questionSection())
            answers.forEach(::write)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeShort(value: Int) {
        write(value ushr DnsWire.BITS_PER_BYTE and DnsWire.BYTE_MASK)
        write(value and DnsWire.BYTE_MASK)
    }

    private fun ByteArrayOutputStream.writeInt(value: Long) {
        writeShort((value ushr (DnsWire.BITS_PER_BYTE * DnsWire.SHORT_LENGTH)).toInt())
        writeShort(value.toInt())
    }
}
