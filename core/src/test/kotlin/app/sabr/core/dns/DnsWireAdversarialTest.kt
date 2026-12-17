package app.sabr.core.dns

import app.sabr.core.dns.DnsTestMessages.TestRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * Adversarial wire input for the DNS parser: truncation at every offset, label and name length
 * limits, compression-pointer loops and pointers into the header, and seeded random mutation.
 * The parser must never throw or hang; it either rejects the message or reads it consistently.
 */
class DnsWireAdversarialTest {

    private val query = DnsTestMessages.query("www.example.com", DnsRecordType.A)

    @Test
    fun `a query truncated at any offset is rejected until the question is complete`() {
        for (length in 0 until query.size) {
            assertNull("length $length", DnsMessageReader.readQuery(query.copyOf(length)))
        }
        assertEquals("www.example.com", DnsMessageReader.readQuery(query)!!.name)
    }

    @Test
    fun `labels of 64 bytes or more and names past 255 bytes are rejected`() {
        assertNotNull(DnsMessageReader.readQuery(queryWithLabels(listOf("a".repeat(MAX_LABEL), "example"))))
        for (length in MAX_LABEL + 1..MAX_LABEL_FIELD) {
            assertNull("label length $length", DnsMessageReader.readQuery(queryWithLabels(listOf("a".repeat(length)))))
        }
        val exactly255 = List(3) { "a".repeat(MAX_LABEL) } + "a".repeat(LAST_LABEL_FOR_255)
        assertNotNull(DnsMessageReader.readQuery(queryWithLabels(exactly255)))
        val over255 = List(3) { "a".repeat(MAX_LABEL) } + "a".repeat(LAST_LABEL_FOR_255 + 1)
        assertNull(DnsMessageReader.readQuery(queryWithLabels(over255)))
    }

    @Test
    fun `responses truncated at any offset never throw and never return a partial answer list`() {
        val response = DnsTestMessages.response(
            query,
            listOf(
                TestRecord(DnsRecordType.CNAME, canonicalName = "edge.example.net"),
                TestRecord(DnsRecordType.A, data = byteArrayOf(1, 2, 3, 4)),
            ),
        )
        val complete = DnsMessageReader.readAnswers(response)!!
        for (length in 0 until response.size) {
            val answers = DnsMessageReader.readAnswers(response.copyOf(length))
            if (answers != null) assertEquals("length $length", complete.size, answers.size)
            DnsMessageReader.addressAnswer(response.copyOf(length), DnsRecordType.A)
        }
    }

    @Test(timeout = 5_000)
    fun `compression loops and pointers into the header are rejected`() {
        for (target in 0 until DnsWire.HEADER_LENGTH + 2) {
            val response = cnameResponseWithRawTarget(byteArrayOf(0xC0.toByte(), target.toByte()))
            DnsMessageReader.readAnswers(response)
        }
        val selfLoopOffset = DnsTestMessages.response(query, emptyList()).size + RECORD_FIXED_BYTES
        assertNull(DnsMessageReader.readAnswers(cnameResponseWithRawTarget(pointer(selfLoopOffset))))
        val twoHopLoop = byteArrayOf(1, 'a'.code.toByte()) + pointer(selfLoopOffset)
        assertNull(DnsMessageReader.readAnswers(cnameResponseWithRawTarget(twoHopLoop)))
    }

    @Test(timeout = 60_000)
    fun `random mutation never throws from any parser entry point`() {
        val random = Random(SEED)
        val seeds = listOf(
            query,
            DnsTestMessages.response(
                query,
                listOf(
                    TestRecord(DnsRecordType.CNAME, canonicalName = "a.example.net"),
                    TestRecord(DnsRecordType.CNAME, canonicalName = "b.example.net"),
                    TestRecord(DnsRecordType.AAAA, data = ByteArray(DnsWire.IPV6_LENGTH)),
                ),
            ),
        )
        repeat(MUTATIONS) {
            val message = mutate(seeds[random.nextInt(seeds.size)], random)
            val parsed = DnsMessageReader.readQuery(message)
            parsed?.let { DnsMessageWriter.nameError(it) }
            DnsMessageReader.readAnswers(message)
            DnsMessageReader.addressAnswer(message, DnsRecordType.A)
            if (parsed != null) DnsMessageReader.isResponseTo(message, parsed)
        }
    }

    private fun queryWithLabels(labels: List<String>): ByteArray = ByteArrayOutputStream().apply {
        write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        labels.forEach { label ->
            write(label.length)
            write(label.toByteArray(Charsets.ISO_8859_1))
        }
        write(0)
        write(byteArrayOf(0, 1, 0, 1))
    }.toByteArray()

    private fun cnameResponseWithRawTarget(target: ByteArray): ByteArray {
        val header = DnsTestMessages.response(query, emptyList())
        header[DnsWire.ANSWER_COUNT_OFFSET + 1] = 1
        return header + pointer(DnsWire.HEADER_LENGTH) +
            byteArrayOf(0, DnsRecordType.CNAME.toByte(), 0, 1, 0, 0, 0, 60, 0, target.size.toByte()) + target
    }

    private fun pointer(offset: Int): ByteArray = byteArrayOf((0xC0 or (offset ushr 8)).toByte(), offset.toByte())

    private fun mutate(seed: ByteArray, random: Random): ByteArray {
        var message = seed.copyOf()
        repeat(random.nextInt(1, MAX_EDITS + 1)) {
            message = when (random.nextInt(EDIT_KINDS)) {
                0 -> message.also { if (it.isNotEmpty()) it[random.nextInt(it.size)] = random.nextInt().toByte() }
                1 -> message.copyOf(random.nextInt(message.size + 1))
                2 -> message + random.nextBytes(random.nextInt(1, MAX_EDITS))
                else -> message.also {
                    if (it.size > DnsWire.HEADER_LENGTH) {
                        it[random.nextInt(DnsWire.HEADER_LENGTH, it.size)] = INTERESTING_BYTES.random(random)
                    }
                }
            }
        }
        return message
    }

    private companion object {
        const val SEED = 1_035
        const val MUTATIONS = 200_000
        const val MAX_EDITS = 6
        const val EDIT_KINDS = 4
        const val MAX_LABEL = 63
        const val MAX_LABEL_FIELD = 0xFF
        const val LAST_LABEL_FOR_255 = 61
        const val RECORD_FIXED_BYTES = 12
        val INTERESTING_BYTES =
            byteArrayOf(0, 1, 0x3F, 0x40, 0x7F, 0x80.toByte(), 0xC0.toByte(), 0xFF.toByte(), '.'.code.toByte())
    }
}
