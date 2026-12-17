package app.sabr.core.dns

import app.sabr.core.dns.DnsWire.BYTE_MASK
import app.sabr.core.dns.DnsWire.readUnsignedShort

object DnsMessageReader {

    fun readQuery(message: ByteArray): DnsQuery? {
        if (message.size < DnsWire.HEADER_LENGTH) return null
        val flags = readUnsignedShort(message, SHORT_FIELD_FLAGS)
        val isStandardQuery = flags and DnsWire.FLAG_RESPONSE == 0 && flags and DnsWire.OPCODE_MASK == 0
        val hasSingleQuestion = readUnsignedShort(message, DnsWire.QUESTION_COUNT_OFFSET) == 1
        if (!isStandardQuery || !hasSingleQuestion) return null
        val name = readUncompressedName(message, DnsWire.HEADER_LENGTH) ?: return null
        val typeOffset = name.end
        if (typeOffset + DnsWire.QUESTION_FIXED_FIELDS > message.size) return null
        return DnsQuery(
            id = readUnsignedShort(message, 0),
            flags = flags,
            name = name.text,
            type = readUnsignedShort(message, typeOffset),
            message = message.copyOf(),
            questionEnd = typeOffset + DnsWire.QUESTION_FIXED_FIELDS,
        )
    }

    fun isResponseTo(response: ByteArray, query: DnsQuery): Boolean =
        response.size >= DnsWire.HEADER_LENGTH &&
            readUnsignedShort(response, 0) == query.id &&
            readUnsignedShort(response, SHORT_FIELD_FLAGS) and DnsWire.FLAG_RESPONSE != 0

    fun readAnswers(response: ByteArray): List<DnsAnswerRecord>? = runCatching {
        val questionCount = readUnsignedShort(response, DnsWire.QUESTION_COUNT_OFFSET)
        val answerCount = readUnsignedShort(response, DnsWire.ANSWER_COUNT_OFFSET)
        var offset = DnsWire.HEADER_LENGTH
        repeat(questionCount) {
            offset = skipName(response, offset) + DnsWire.QUESTION_FIXED_FIELDS
        }
        List(answerCount) {
            val record = readRecord(response, offset)
            offset = record.second
            record.first
        }
    }.getOrNull()

    fun addressAnswer(response: ByteArray, type: Int): AddressAnswer? {
        val answers = readAnswers(response) ?: return null
        val matching = answers.filter { it.type == type }
        val ttl = matching.minOfOrNull { it.ttlSeconds } ?: 0L
        return AddressAnswer(matching.map { it.data }, ttl)
    }

    private fun readRecord(message: ByteArray, start: Int): Pair<DnsAnswerRecord, Int> {
        val fieldsOffset = skipName(message, start)
        val type = readUnsignedShort(message, fieldsOffset)
        val ttl = DnsWire.readUnsignedInt(message, fieldsOffset + DnsWire.SHORT_LENGTH * 2)
        val dataLength = readUnsignedShort(message, fieldsOffset + DnsWire.SHORT_LENGTH * 2 + DnsWire.INT_LENGTH)
        val dataOffset = fieldsOffset + DnsWire.FIXED_RECORD_FIELDS
        require(dataOffset + dataLength <= message.size)
        val target = if (type == DnsRecordType.CNAME) readName(message, dataOffset) else null
        val record = DnsAnswerRecord(
            type = type,
            ttlSeconds = ttl,
            data = message.copyOfRange(dataOffset, dataOffset + dataLength),
            canonicalName = target,
        )
        return record to dataOffset + dataLength
    }

    private fun skipName(message: ByteArray, start: Int): Int {
        var offset = start
        while (true) {
            val length = message[offset].toInt() and BYTE_MASK
            when {
                length == 0 -> return offset + 1
                length and DnsWire.POINTER_MASK == DnsWire.POINTER_MASK -> return offset + DnsWire.SHORT_LENGTH
                else -> offset += length + 1
            }
        }
    }

    private fun readName(message: ByteArray, start: Int): String {
        val labels = mutableListOf<String>()
        var offset = start
        var jumps = 0
        var totalLength = 0
        while (true) {
            val length = message[offset].toInt() and BYTE_MASK
            when {
                length == 0 -> return labels.joinToString(".")
                length and DnsWire.POINTER_MASK == DnsWire.POINTER_MASK -> {
                    jumps += 1
                    require(jumps <= DnsWire.MAX_POINTER_JUMPS)
                    offset = readUnsignedShort(message, offset) and DnsWire.POINTER_OFFSET_MASK
                }
                else -> {
                    totalLength += length + 1
                    require(totalLength <= DnsWire.MAX_NAME_LENGTH)
                    labels += String(message, offset + 1, length, Charsets.ISO_8859_1)
                    offset += length + 1
                }
            }
        }
    }

    private fun readUncompressedName(message: ByteArray, start: Int): ParsedName? {
        val labels = mutableListOf<String>()
        var offset = start
        while (offset < message.size) {
            val length = message[offset].toInt() and BYTE_MASK
            if (length == 0) {
                return ParsedName(labels.joinToString("."), offset + 1)
                    .takeIf { offset + 1 - start <= DnsWire.MAX_NAME_LENGTH }
            }
            val labelEnd = offset + 1 + length
            if (length and DnsWire.POINTER_MASK != 0 || labelEnd > message.size) return null
            labels += String(message, offset + 1, length, Charsets.ISO_8859_1)
            offset = labelEnd
        }
        return null
    }

    private const val SHORT_FIELD_FLAGS = 2

    private class ParsedName(val text: String, val end: Int)
}

class DnsAnswerRecord(
    val type: Int,
    val ttlSeconds: Long,
    val data: ByteArray,
    val canonicalName: String?,
)
