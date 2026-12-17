package app.sabr.core.blocklist

import java.nio.ByteBuffer
import java.util.zip.CRC32

class CorruptBlocklistException(message: String) : Exception(message)

class GolombCodedSet private constructor(
    private val buffer: ByteBuffer,
    private val format: GolombFormat,
) {
    val valueCount: Int get() = format.valueCount

    fun containsDomain(domain: String): Boolean = containsValue(format.reduce(DomainHash.of(domain)))

    private fun containsValue(value: Long): Boolean {
        val block = lastBlockStartingAtOrBelow(value)
        if (block < 0) return false
        var current = blockFirstValue(block)
        if (current == value) return true
        val reader = RiceReader(buffer, format.dataStart, blockBitOffset(block), format.riceBits)
        repeat(valuesInBlock(block) - 1) {
            current += reader.next()
            if (current >= value) return current == value
        }
        return false
    }

    private fun lastBlockStartingAtOrBelow(value: Long): Int {
        var low = 0
        var high = format.blockCount - 1
        var found = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (blockFirstValue(middle) <= value) {
                found = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }

    private fun valuesInBlock(block: Int): Int =
        minOf(format.blockSize, format.valueCount - block * format.blockSize)

    private fun blockFirstValue(block: Int): Long =
        buffer.getLong(format.indexStart + block * GolombFormat.INDEX_ENTRY_BYTES)

    private fun blockBitOffset(block: Int): Long =
        buffer.getLong(format.indexStart + block * GolombFormat.INDEX_ENTRY_BYTES + Long.SIZE_BYTES)

    companion object {
        fun read(buffer: ByteBuffer): GolombCodedSet {
            val format = GolombFormat.read(buffer)
            verifyChecksum(buffer, format)
            return GolombCodedSet(buffer, format)
        }

        private fun verifyChecksum(buffer: ByteBuffer, format: GolombFormat) {
            val checked = buffer.duplicate()
            checked.position(format.indexStart)
            checked.limit(format.dataStart + format.dataLength)
            val crc = CRC32().apply {
                update(format.checkedHeaderBytes())
                update(checked)
            }
            if (crc.value.toInt() != format.checksum) throw CorruptBlocklistException("Checksum mismatch")
        }
    }
}

private class RiceReader(
    private val buffer: ByteBuffer,
    private val dataStart: Int,
    private var bitPosition: Long,
    private val riceBits: Int,
) {
    private var loadedByteIndex = NO_BYTE
    private var loadedByte = 0

    fun next(): Long {
        var quotient = 0L
        while (readBit() == 1) quotient++
        var remainder = 0L
        repeat(riceBits) { remainder = (remainder shl 1) or readBit().toLong() }
        return (quotient shl riceBits) or remainder
    }

    private fun readBit(): Int {
        val byteIndex = (bitPosition ushr BYTE_SHIFT).toInt()
        if (byteIndex != loadedByteIndex) {
            loadedByte = buffer.get(dataStart + byteIndex).toInt()
            loadedByteIndex = byteIndex
        }
        val bit = (loadedByte ushr (BIT_INDEX_MASK - (bitPosition and BIT_INDEX_MASK.toLong()).toInt())) and 1
        bitPosition++
        return bit
    }

    private companion object {
        const val BYTE_SHIFT = 3
        const val BIT_INDEX_MASK = 7
        const val NO_BYTE = -1
    }
}
