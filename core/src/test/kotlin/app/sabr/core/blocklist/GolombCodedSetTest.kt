package app.sabr.core.blocklist

import app.sabr.core.dns.DomainName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class GolombCodedSetTest {

    private val members = List(5_000) { "member$it.example" }

    private fun setOf(domains: List<String>): GolombCodedSet =
        GolombCodedSet.read(ByteBuffer.wrap(GolombCodedSetWriter.encode(domains)))

    @Test
    fun `every member is found`() {
        val set = setOf(members)
        assertTrue(members.all(set::containsDomain))
    }

    @Test
    fun `non members are almost never found`() {
        val set = setOf(members)
        val falsePositives = (0 until 200_000).count { set.containsDomain("absent$it.example") }
        assertTrue("false positives: $falsePositives", falsePositives <= 1)
    }

    @Test
    fun `single entry and block boundaries work`() {
        assertTrue(setOf(listOf("only.example")).containsDomain("only.example"))
        val exactBlocks = List(128) { "edge$it.example" }
        val set = setOf(exactBlocks)
        assertTrue(exactBlocks.all(set::containsDomain))
    }

    @Test(expected = CorruptBlocklistException::class)
    fun `a flipped data bit is detected`() {
        val bytes = GolombCodedSetWriter.encode(members)
        bytes[bytes.size - 10] = (bytes[bytes.size - 10].toInt() xor 0x10).toByte()
        GolombCodedSet.read(ByteBuffer.wrap(bytes))
    }

    @Test(expected = CorruptBlocklistException::class)
    fun `a wrong magic header is detected`() {
        val bytes = GolombCodedSetWriter.encode(members).also { it[0] = 'X'.code.toByte() }
        GolombCodedSet.read(ByteBuffer.wrap(bytes))
    }

    @Test(expected = CorruptBlocklistException::class)
    fun `a truncated file is detected`() {
        val bytes = GolombCodedSetWriter.encode(members)
        GolombCodedSet.read(ByteBuffer.wrap(bytes.copyOf(bytes.size / 2)))
    }

    @Test(expected = CorruptBlocklistException::class)
    fun `an empty file is detected`() {
        GolombCodedSet.read(ByteBuffer.wrap(ByteArray(0)))
    }

    @Test
    fun `matcher checks subdomains but not lookalikes`() {
        val matcher = GolombDomainMatcher(setOf(listOf("blocked.example")))
        assertTrue(matcher.matches(DomainName.parse("blocked.example")!!))
        assertTrue(matcher.matches(DomainName.parse("a.b.BLOCKED.example.")!!))
        assertFalse(matcher.matches(DomainName.parse("notblocked.example")!!))
        assertFalse(matcher.matches(DomainName.parse("example")!!))
    }

    @Test
    fun `size stays near the theoretical bound`() {
        val domains = List(100_000) { "size$it.example" }
        val bitsPerEntry = GolombCodedSetWriter.encode(domains).size * 8.0 / domains.size
        assertTrue("bits per entry: $bitsPerEntry", bitsPerEntry < 30.0)
        assertEquals(domains.size, setOf(domains).valueCount)
    }
}
