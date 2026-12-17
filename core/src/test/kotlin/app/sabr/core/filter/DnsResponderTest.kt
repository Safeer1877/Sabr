package app.sabr.core.filter

import app.sabr.core.dns.DnsMessageReader
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DnsResponseCode
import app.sabr.core.dns.DnsTestMessages
import app.sabr.core.dns.DnsTestMessages.TestRecord
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsResponderTest {

    private val blocked = mutableListOf<BlockReason>()
    private val upstreamQueries = mutableListOf<String>()
    private var upstreamAnswer: (ByteArray) -> ByteArray? = { query ->
        DnsTestMessages.response(
            query,
            listOf(TestRecord(DnsRecordType.A, data = byteArrayOf(93, 184.toByte(), 216.toByte(), 34))),
        )
    }
    private val responder = DnsResponder(
        decider = DnsQueryDecider({ FilterTestFixtures.readyRules() }, { setOf(BlockCategory.ADULT) }),
        upstream = { message ->
            upstreamQueries += DnsMessageReader.readQuery(message)!!.name
            upstreamAnswer(message)
        },
        blockListener = { blocked += it },
    )

    private fun responseCode(response: ByteArray): Int = (response[3].toInt() and 0xF)

    @Test
    fun `blocked names get name error without asking upstream`() {
        val response = responder.respond(DnsTestMessages.query("www.adult.example", DnsRecordType.A))!!
        assertEquals(DnsResponseCode.NAME_ERROR, responseCode(response))
        assertTrue(upstreamQueries.isEmpty())
        assertEquals(listOf(BlockReason.ADULT), blocked)
    }

    @Test
    fun `allowed names are forwarded unchanged`() {
        val query = DnsTestMessages.query("example.org", DnsRecordType.A)
        val response = responder.respond(query)!!
        assertEquals(DnsResponseCode.NO_ERROR, responseCode(response))
        assertEquals(listOf("example.org"), upstreamQueries)
        assertArrayEquals(
            byteArrayOf(93, 184.toByte(), 216.toByte(), 34),
            DnsMessageReader.readAnswers(response)!!.single().data,
        )
    }

    @Test
    fun `allowed names that alias a blocked name are blocked`() {
        upstreamAnswer = { query ->
            DnsTestMessages.response(
                query,
                listOf(
                    TestRecord(DnsRecordType.CNAME, canonicalName = "cdn.adult.example"),
                    TestRecord(DnsRecordType.A, data = byteArrayOf(1, 2, 3, 4)),
                ),
            )
        }
        val response = responder.respond(DnsTestMessages.query("innocent.example.org", DnsRecordType.A))!!
        assertEquals(DnsResponseCode.NAME_ERROR, responseCode(response))
    }

    @Test
    fun `safe search answers the original name with the safe addresses`() {
        upstreamAnswer = { query ->
            DnsTestMessages.response(query, listOf(TestRecord(DnsRecordType.A, data = byteArrayOf(216.toByte(), 239.toByte(), 38, 120))))
        }
        val query = DnsTestMessages.query("www.google.com", DnsRecordType.A)
        val response = responder.respond(query)!!
        assertEquals(listOf("forcesafesearch.google.com"), upstreamQueries)
        assertTrue(DnsMessageReader.isResponseTo(response, DnsMessageReader.readQuery(query)!!))
        assertArrayEquals(
            byteArrayOf(216.toByte(), 239.toByte(), 38, 120),
            DnsMessageReader.readAnswers(response)!!.single().data,
        )
    }

    @Test
    fun `upstream failure becomes server failure, never an unfiltered answer`() {
        upstreamAnswer = { null }
        val response = responder.respond(DnsTestMessages.query("example.org", DnsRecordType.A))!!
        assertEquals(DnsResponseCode.SERVER_FAILURE, responseCode(response))
    }

    @Test
    fun `answers with a mismatched id are rejected`() {
        upstreamAnswer = { query ->
            DnsTestMessages.response(query, emptyList()).also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        }
        val response = responder.respond(DnsTestMessages.query("example.org", DnsRecordType.A))!!
        assertEquals(DnsResponseCode.SERVER_FAILURE, responseCode(response))
    }

    @Test
    fun `unparseable packets are dropped`() {
        assertNull(responder.respond(ByteArray(5)))
    }
}
