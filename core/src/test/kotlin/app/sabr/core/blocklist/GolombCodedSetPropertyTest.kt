package app.sabr.core.blocklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.random.Random

/**
 * Property tests for the compressed blocklist. They compare the decoder with an exact model
 * (the set of reduced hashes) instead of sampling, so an off-by-one in Rice decoding or in the
 * block index fails deterministically, and they corrupt every bit of a file to prove that a
 * damaged list is rejected (fail closed) rather than silently matching nothing.
 */
class GolombCodedSetPropertyTest {

    @Test
    fun `lookups agree exactly with the reduced hash model across block boundaries`() {
        val random = Random(SEED)
        repeat(CONFIGURATIONS) { round ->
            val riceBits = random.nextInt(1, MAX_TESTED_RICE_BITS + 1)
            val blockSize = random.nextInt(1, MAX_TESTED_BLOCK_SIZE + 1)
            val blocks = random.nextInt(1, MAX_TESTED_BLOCKS + 1)
            val count = (blocks * blockSize + random.nextInt(-1, 2)).coerceAtLeast(1)
            val members = List(count) { "m$round-$it.example" }
            val set = GolombCodedSet.read(ByteBuffer.wrap(GolombCodedSetWriter.encode(members, riceBits, blockSize)))
            val model = GolombFormat(count, riceBits, blockSize, 1, 1, 0, 0)
            val reduced = members.map { model.reduce(DomainHash.of(it)) }.toHashSet()
            val probes = members + List(PROBES_PER_CONFIGURATION) { "p$round-${random.nextLong()}.example" }
            probes.forEach { probe ->
                val expected = model.reduce(DomainHash.of(probe)) in reduced
                assertEquals(
                    "rice=$riceBits block=$blockSize count=$count probe=$probe",
                    expected,
                    set.containsDomain(probe),
                )
            }
        }
    }

    @Test
    fun `every single bit flip is rejected or leaves every answer unchanged`() {
        val members = List(SMALL_SET_SIZE) { "flip$it.example" }
        val original = GolombCodedSetWriter.encode(members, riceBits = SMALL_RICE_BITS, blockSize = SMALL_BLOCK_SIZE)
        val probes = members + List(PROBES_PER_CONFIGURATION) { "absent$it.example" }
        val reference = GolombCodedSet.read(ByteBuffer.wrap(original))
        val expected = probes.map(reference::containsDomain)
        val silentlyChanged = mutableListOf<Int>()
        for (bit in 0 until original.size * Byte.SIZE_BITS) {
            val corrupted = original.copyOf()
            val index = bit / Byte.SIZE_BITS
            corrupted[index] = (corrupted[index].toInt() xor (1 shl bit % Byte.SIZE_BITS)).toByte()
            val loaded = runCatching { GolombCodedSet.read(ByteBuffer.wrap(corrupted)) }.getOrNull() ?: continue
            val answers = runCatching { probes.map(loaded::containsDomain) }.getOrNull()
            if (answers != expected) silentlyChanged += bit
        }
        assertTrue(
            "bits whose corruption was accepted and changed answers: $silentlyChanged",
            silentlyChanged.isEmpty(),
        )
    }

    @Test
    fun `random byte corruption never loads a set that answers differently`() {
        val random = Random(SEED)
        val members = List(SMALL_SET_SIZE) { "noise$it.example" }
        val original = GolombCodedSetWriter.encode(members)
        val probes = members + List(PROBES_PER_CONFIGURATION) { "absent$it.example" }
        val expected = probes.map(GolombCodedSet.read(ByteBuffer.wrap(original))::containsDomain)
        repeat(RANDOM_CORRUPTIONS) {
            val corrupted = original.copyOf()
            repeat(random.nextInt(1, MAX_CORRUPTED_BYTES + 1)) {
                corrupted[random.nextInt(corrupted.size)] = random.nextInt().toByte()
            }
            val loaded = runCatching { GolombCodedSet.read(ByteBuffer.wrap(corrupted)) }.getOrNull() ?: return@repeat
            if (corrupted.contentEquals(original)) return@repeat
            assertEquals(expected, runCatching { probes.map(loaded::containsDomain) }.getOrNull())
        }
    }

    private companion object {
        const val SEED = 20_261_217
        const val CONFIGURATIONS = 300
        const val MAX_TESTED_RICE_BITS = 30
        const val MAX_TESTED_BLOCK_SIZE = 70
        const val MAX_TESTED_BLOCKS = 12
        const val PROBES_PER_CONFIGURATION = 200
        const val SMALL_SET_SIZE = 40
        const val SMALL_RICE_BITS = 8
        const val SMALL_BLOCK_SIZE = 16
        const val RANDOM_CORRUPTIONS = 5_000
        const val MAX_CORRUPTED_BYTES = 4
    }
}
