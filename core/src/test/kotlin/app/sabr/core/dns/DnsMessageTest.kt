package app.sabr.core.dns

import app.sabr.core.dns.DnsTestMessages.TestRecord
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsMessageTest {

    private val query = DnsTestMessages.query("www.example.com", DnsRecordType.A)

    @Test
    fun `parses a standard query`() {
        val parsed = DnsMessageReader.readQuery(query)!!
        assertEquals("www.example.com", parsed.name)
        assertEquals(DnsRecordType.A, parsed.type)
    }

    @Test
    fun `rejects truncated, response and compressed queries`() {
        assertNull(DnsMessageReader.readQuery(query.copyOf(11)))
        assertNull(DnsMessageReader.readQuery(query.copyOf(query.size - 2)))
        val response = query.copyOf().also { it[2] = (it[2].toInt() or 0x80).toByte() }
        assertNull(DnsMessageReader.readQuery(response))
        val compressed = query.copyOf().also { it[12] = 0xC0.toByte() }
        assertNull(DnsMessageReader.readQuery(compressed))
    }

    @Test
    fun `name error keeps id and question and sets response flags`() {
        val parsed = DnsMessageReader.readQuery(query)!!
        val answer = DnsMessageWriter.nameError(parsed)
        assertEquals(parsed.id, DnsWire.readUnsignedShort(answer, 0))
        val flags = DnsWire.readUnsignedShort(answer, 2)
        assertEquals(DnsResponseCode.NAME_ERROR, flags and 0xF)
        assertTrue(flags and 0x8000 != 0)
        assertTrue(flags and 0x0100 != 0)
        assertArrayEquals(query.copyOfRange(12, query.size), answer.copyOfRange(12, query.size))
        assertTrue(DnsMessageReader.isResponseTo(answer, parsed))
    }

    @Test
    fun `blocked and empty answers carry a 60 second negative caching SOA`() {
        val parsed = DnsMessageReader.readQuery(query)!!
        listOf(DnsMessageWriter.nameError(parsed), DnsMessageWriter.emptyAnswer(parsed)).forEach { answer ->
            assertEquals(1, DnsWire.readUnsignedShort(answer, 8))
            val authority = query.size
            assertEquals(0xC00C, DnsWire.readUnsignedShort(answer, authority))
            assertEquals(DnsRecordType.SOA, DnsWire.readUnsignedShort(answer, authority + 2))
            assertEquals(60L, DnsWire.readUnsignedInt(answer, authority + 6))
            assertEquals(60L, DnsWire.readUnsignedInt(answer, answer.size - 4))
            assertEquals(answer.size - authority - 12, DnsWire.readUnsignedShort(answer, authority + 10))
        }
        assertEquals(0, DnsWire.readUnsignedShort(DnsMessageWriter.serverFailure(parsed), 8))
    }

    @Test
    fun `server failure and empty answer carry the right codes`() {
        val parsed = DnsMessageReader.readQuery(query)!!
        assertEquals(
            DnsResponseCode.SERVER_FAILURE,
            DnsWire.readUnsignedShort(DnsMessageWriter.serverFailure(parsed), 2) and 0xF,
        )
        val empty = DnsMessageWriter.emptyAnswer(parsed)
        assertEquals(DnsResponseCode.NO_ERROR, DnsWire.readUnsignedShort(empty, 2) and 0xF)
        assertEquals(0, DnsWire.readUnsignedShort(empty, 6))
    }

    @Test
    fun `address answer is readable and capped`() {
        val parsed = DnsMessageReader.readQuery(query)!!
        val answer = DnsMessageWriter.addressAnswer(parsed, AddressAnswer(listOf(byteArrayOf(1, 2, 3, 4)), 86_400))
        val records = DnsMessageReader.readAnswers(answer)!!
        assertEquals(1, records.size)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), records.single().data)
        assertEquals(300L, records.single().ttlSeconds)
    }

    @Test
    fun `reads compressed canonical names from upstream answers`() {
        val response = DnsTestMessages.response(
            query,
            listOf(
                TestRecord(DnsRecordType.CNAME, canonicalName = "cdn.example.net"),
                TestRecord(DnsRecordType.A, data = byteArrayOf(9, 9, 9, 9)),
            ),
        )
        val records = DnsMessageReader.readAnswers(response)!!
        assertEquals("cdn.example.net", records.first().canonicalName)
        val addresses = DnsMessageReader.addressAnswer(response, DnsRecordType.A)!!
        assertArrayEquals(byteArrayOf(9, 9, 9, 9), addresses.addresses.single())
    }

    @Test
    fun `malformed and self-referencing upstream answers are rejected`() {
        val response = DnsTestMessages.response(
            query,
            listOf(TestRecord(DnsRecordType.A, data = byteArrayOf(1, 2, 3, 4))),
        )
        assertNull(DnsMessageReader.readAnswers(response.copyOf(response.size - 3)))
        val looping = DnsTestMessages.response(query, listOf(TestRecord(DnsRecordType.CNAME, data = byteArrayOf(0, 0))))
        val pointerOffset = looping.size - 2
        looping[pointerOffset] = (0xC0 or (pointerOffset ushr 8)).toByte()
        looping[pointerOffset + 1] = pointerOffset.toByte()
        assertNull(DnsMessageReader.readAnswers(looping))
    }
}
