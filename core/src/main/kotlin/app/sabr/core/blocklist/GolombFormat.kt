package app.sabr.core.blocklist

import java.nio.ByteBuffer

internal class GolombFormat(
    val domainCount: Int,
    val riceBits: Int,
    val blockSize: Int,
    val valueCount: Int,
    val blockCount: Int,
    val dataLength: Int,
    val checksum: Int,
) {
    val indexStart: Int get() = HEADER_BYTES
    val dataStart: Int get() = HEADER_BYTES + blockCount * INDEX_ENTRY_BYTES

    private val range: ULong get() = domainCount.toULong() shl riceBits

    fun reduce(hash: Long): Long = (hash.toULong() % range).toLong()

    fun writeHeader(buffer: ByteBuffer) {
        buffer.put(MAGIC)
        buffer.putInt(domainCount)
        buffer.putInt(riceBits)
        buffer.putInt(blockSize)
        buffer.putInt(valueCount)
        buffer.putInt(blockCount)
        buffer.putInt(dataLength)
        buffer.putInt(checksum)
    }

    /**
     * The header bytes covered by the checksum: everything except the checksum field itself.
     * Covering them matters because `domainCount` and `riceBits` change how every lookup is
     * computed, so a corrupted header must be rejected instead of silently matching nothing.
     */
    fun checkedHeaderBytes(): ByteArray {
        val header = ByteBuffer.allocate(HEADER_BYTES)
        writeHeader(header)
        return header.array().copyOf(HEADER_BYTES - Int.SIZE_BYTES)
    }

    companion object {
        val MAGIC: ByteArray = "SABRGCS2".toByteArray(Charsets.US_ASCII)
        const val INDEX_ENTRY_BYTES = Long.SIZE_BYTES * 2
        const val DEFAULT_RICE_BITS = 26
        const val DEFAULT_BLOCK_SIZE = 64
        private const val HEADER_FIELDS = 7
        val HEADER_BYTES: Int = MAGIC.size + HEADER_FIELDS * Int.SIZE_BYTES
        private const val MAX_RICE_BITS = 40

        fun read(buffer: ByteBuffer): GolombFormat {
            if (buffer.limit() < HEADER_BYTES) throw CorruptBlocklistException("Too short")
            val magic = ByteArray(MAGIC.size).also { buffer.duplicate().get(it) }
            if (!magic.contentEquals(MAGIC)) throw CorruptBlocklistException("Unknown format")
            var offset = MAGIC.size
            fun nextInt(): Int = buffer.getInt(offset).also { offset += Int.SIZE_BYTES }
            val format = GolombFormat(
                domainCount = nextInt(),
                riceBits = nextInt(),
                blockSize = nextInt(),
                valueCount = nextInt(),
                blockCount = nextInt(),
                dataLength = nextInt(),
                checksum = nextInt(),
            )
            format.validate(buffer.limit())
            return format
        }
    }

    private fun validate(bufferLength: Int) {
        val isConsistent = domainCount > 0 &&
            riceBits in 1..MAX_RICE_BITS &&
            blockSize > 0 &&
            valueCount in 1..domainCount &&
            blockCount == (valueCount + blockSize - 1) / blockSize &&
            dataLength >= 0 &&
            dataStart.toLong() + dataLength <= bufferLength
        if (!isConsistent) throw CorruptBlocklistException("Inconsistent header")
    }
}
