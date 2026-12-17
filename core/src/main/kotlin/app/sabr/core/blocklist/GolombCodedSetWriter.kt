package app.sabr.core.blocklist

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32

object GolombCodedSetWriter {

    fun encode(
        domains: Collection<String>,
        riceBits: Int = GolombFormat.DEFAULT_RICE_BITS,
        blockSize: Int = GolombFormat.DEFAULT_BLOCK_SIZE,
    ): ByteArray {
        require(domains.isNotEmpty()) { "A blocklist needs at least one domain" }
        val sizing = GolombFormat(domains.size, riceBits, blockSize, 1, 1, 0, 0)
        val values = domains.map { sizing.reduce(DomainHash.of(it)) }.distinct().sorted()
        val blocks = values.chunked(blockSize)
        val bits = RiceWriter(riceBits)
        val index = ByteBuffer.allocate(blocks.size * GolombFormat.INDEX_ENTRY_BYTES)
        blocks.forEach { block ->
            index.putLong(block.first())
            index.putLong(bits.position)
            block.zipWithNext { previous, next -> bits.write(next - previous) }
        }
        val data = bits.toByteArray()
        val unsigned = GolombFormat(
            domains.size,
            riceBits,
            blockSize,
            values.size,
            blocks.size,
            data.size,
            checksum = 0,
        )
        val checksum = CRC32().apply {
            update(unsigned.checkedHeaderBytes())
            update(index.array())
            update(data)
        }.value.toInt()
        val format = GolombFormat(domains.size, riceBits, blockSize, values.size, blocks.size, data.size, checksum)
        return ByteBuffer.allocate(GolombFormat.HEADER_BYTES + index.capacity() + data.size).apply {
            format.writeHeader(this)
            put(index.array())
            put(data)
        }.array()
    }
}

private class RiceWriter(private val riceBits: Int) {
    private val output = ByteArrayOutputStream()
    private var currentByte = 0
    private var bitsInCurrentByte = 0
    var position = 0L
        private set

    fun write(value: Long) {
        repeat((value ushr riceBits).toInt()) { writeBit(1) }
        writeBit(0)
        for (shift in riceBits - 1 downTo 0) writeBit(((value ushr shift) and 1L).toInt())
    }

    fun toByteArray(): ByteArray {
        if (bitsInCurrentByte > 0) output.write(currentByte shl (Byte.SIZE_BITS - bitsInCurrentByte))
        return output.toByteArray()
    }

    private fun writeBit(bit: Int) {
        currentByte = (currentByte shl 1) or bit
        bitsInCurrentByte++
        position++
        if (bitsInCurrentByte == Byte.SIZE_BITS) {
            output.write(currentByte)
            currentByte = 0
            bitsInCurrentByte = 0
        }
    }
}
