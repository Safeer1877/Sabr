package app.sabr.core.filter

import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DnsResponseCode
import app.sabr.core.dns.DnsTestMessages
import app.sabr.core.dns.DnsTestMessages.TestRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * Fail-closed properties of the whole filter (parser, decider and responder together).
 *
 * 1. The name Sabr checks is a superset of what the upstream resolver will look up: whatever
 *    bytes a client puts in front of a blocked name (dots inside labels, 0x20 case, Latin-1,
 *    control bytes), the query is answered locally and never forwarded.
 * 2. Differential CNAME check: an independent, strict reference parser reads every mutated
 *    upstream response. Whenever Sabr passes a response through unchanged, the reference parser
 *    must not see a blocked alias in it.
 */
class DnsFilterPropertyTest {

    private val forwarded = mutableListOf<ByteArray>()
    private var upstreamAnswer: (ByteArray) -> ByteArray? = { null }
    private val decider = DnsQueryDecider({ FilterTestFixtures.readyRules() }, { BlockCategory.entries.toSet() })
    private val responder = DnsResponder(
        decider = decider,
        upstream = { message ->
            forwarded += message
            upstreamAnswer(message)
        },
        blockListener = {},
    )

    @Test
    fun `any bytes in front of a blocked name are answered locally and never forwarded`() {
        val random = Random(SEED)
        val blockedSuffixes = listOf(listOf("adult", "example"), listOf("dns", "google"), listOf("reddit", "com"))
        repeat(ITERATIONS) {
            val prefix = List(random.nextInt(0, MAX_PREFIX_LABELS + 1)) { randomLabel(random) }
            val suffix = blockedSuffixes.random(random).map { label -> label.randomCase(random) }
            val labels = prefix + suffix
            if (labels.sumOf { it.size + 1 } + 1 > MAX_WIRE_NAME) return@repeat
            val response = responder.respond(queryWithLabels(labels, randomType(random)))
            assertTrue("forwarded ${labels.map(::String)}", forwarded.isEmpty())
            val code = response?.let { it[RCODE_OFFSET].toInt() and RCODE_MASK }
            assertTrue(
                "answered ${labels.map(::String)} with $code",
                response == null || code == DnsResponseCode.NAME_ERROR,
            )
        }
    }

    @Test
    fun `whenever an upstream answer is passed through, a strict reference parser finds no blocked alias`() {
        val random = Random(SEED)
        val query = DnsTestMessages.query("www.allowed.org", DnsRecordType.A)
        val seed = DnsTestMessages.response(
            query,
            listOf(
                TestRecord(DnsRecordType.CNAME, canonicalName = "cdn.allowed.net"),
                TestRecord(DnsRecordType.CNAME, canonicalName = "www.adult.example"),
                TestRecord(DnsRecordType.A, data = byteArrayOf(1, 2, 3, 4)),
            ),
        )
        var passedThrough = 0
        var agreed = 0
        repeat(ITERATIONS) {
            val mutated = mutateBody(seed, random)
            upstreamAnswer = { mutated }
            val response = responder.respond(query) ?: return@repeat
            val reference = ReferenceDnsParser.cnameTargets(mutated)
            if (response.contentEquals(mutated)) {
                passedThrough++
                val blockedAlias = reference?.firstOrNull(decider::isBlockedAlias)
                assertEquals("passed through a response aliasing $blockedAlias", null, blockedAlias)
            }
            if (reference != null && reference.none(decider::isBlockedAlias)) agreed++
        }
        assertTrue("the mutations should exercise the pass-through path", passedThrough > 0)
        assertTrue("the mutations should produce responses both parsers accept", agreed > 0)
    }

    @Test
    fun `mixed case blocked names are blocked`() {
        val random = Random(SEED)
        repeat(ITERATIONS) {
            val labels = listOf("www", "explicit", "test").map { it.randomCase(random) }
            val name = labels.joinToString(".") { String(it, Charsets.ISO_8859_1) }
            assertFalse(name, decider.decide(name, DnsRecordType.A) is DnsDecision.Forward)
        }
    }

    private fun randomLabel(random: Random): ByteArray {
        val alphabet = random.nextInt(3)
        return ByteArray(random.nextInt(1, MAX_RANDOM_LABEL + 1)) {
            when (alphabet) {
                0 -> LDH[random.nextInt(LDH.length)].code.toByte()
                1 -> PUNCTUATION[random.nextInt(PUNCTUATION.length)].code.toByte()
                else -> random.nextInt(BYTE_VALUES).toByte()
            }
        }
    }

    private fun String.randomCase(random: Random): ByteArray =
        map { if (random.nextBoolean()) it.uppercaseChar() else it }.joinToString("").toByteArray(Charsets.ISO_8859_1)

    private fun randomType(random: Random): Int =
        listOf(DnsRecordType.A, DnsRecordType.AAAA, DnsRecordType.HTTPS, DnsRecordType.CNAME, ANY_TYPE).random(random)

    private fun queryWithLabels(labels: List<ByteArray>, type: Int): ByteArray = ByteArrayOutputStream().apply {
        write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        labels.forEach { label ->
            write(label.size)
            write(label)
        }
        write(0)
        write(byteArrayOf(0, type.toByte(), 0, 1))
    }.toByteArray()

    private fun mutateBody(seed: ByteArray, random: Random): ByteArray {
        var message = seed.copyOf()
        repeat(random.nextInt(1, MAX_EDITS + 1)) {
            message = when (random.nextInt(EDIT_KINDS)) {
                0 -> message.also { it[random.nextInt(FIRST_MUTABLE_BYTE, it.size)] = random.nextInt().toByte() }
                1 -> message.copyOf(random.nextInt(FIRST_MUTABLE_BYTE + 1, message.size + 1))
                2 -> message + random.nextBytes(random.nextInt(1, MAX_EDITS))
                else -> message.also { it[random.nextInt(FIRST_MUTABLE_BYTE, it.size)] = INTERESTING.random(random) }
            }
        }
        return message
    }

    private companion object {
        const val SEED = 2_308
        const val ITERATIONS = 50_000
        const val MAX_PREFIX_LABELS = 3
        const val MAX_RANDOM_LABEL = 12
        const val MAX_WIRE_NAME = 255
        const val BYTE_VALUES = 256
        const val RCODE_OFFSET = 3
        const val RCODE_MASK = 0xF
        const val ANY_TYPE = 255
        const val MAX_EDITS = 4
        const val EDIT_KINDS = 4

        /** Keeps the ID and the response flag so the mutation reaches the CNAME check. */
        const val FIRST_MUTABLE_BYTE = 4
        const val LDH = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        const val PUNCTUATION = ". *\u0000\t\u00AD\u00E9\u00DF\u00FF/@"
        val INTERESTING =
            byteArrayOf(0, 1, 5, 0x3F, 0x40, 0x80.toByte(), 0xC0.toByte(), 0xC0.toByte(), 0x0C, 0xFF.toByte())
    }
}

/**
 * An independent, deliberately strict DNS reader used only as a test oracle. It follows
 * compression pointers with a visited set instead of a jump counter and bounds-checks every read.
 */
private object ReferenceDnsParser {
    private const val HEADER = 12
    private const val TYPE_CNAME = 5

    fun cnameTargets(message: ByteArray): List<String>? = runCatching {
        val reader = Reader(message)
        val questions = reader.u16(4)
        val answers = reader.u16(6)
        var offset = HEADER
        repeat(questions) { offset = reader.nameEnd(offset) + 4 }
        buildList {
            repeat(answers) {
                val fields = reader.nameEnd(offset)
                val type = reader.u16(fields)
                val length = reader.u16(fields + 8)
                val data = fields + 10
                require(data + length <= message.size)
                if (type == TYPE_CNAME) add(reader.name(data))
                offset = data + length
            }
        }
    }.getOrNull()

    private class Reader(private val bytes: ByteArray) {
        fun u8(offset: Int): Int {
            require(offset in bytes.indices)
            return bytes[offset].toInt() and 0xFF
        }

        fun u16(offset: Int): Int = (u8(offset) shl 8) or u8(offset + 1)

        fun nameEnd(start: Int): Int {
            var offset = start
            while (true) {
                val length = u8(offset)
                when {
                    length == 0 -> return offset + 1
                    length >= 0xC0 -> return offset + 2.also { u8(offset + 1) }
                    else -> offset += length + 1
                }
            }
        }

        fun name(start: Int): String {
            val labels = mutableListOf<String>()
            val visited = mutableSetOf<Int>()
            var offset = start
            while (true) {
                require(visited.add(offset))
                val length = u8(offset)
                when {
                    length == 0 -> return labels.joinToString(".")
                    length >= 0xC0 -> offset = u16(offset) and 0x3FFF
                    else -> {
                        require(offset + length < bytes.size)
                        labels += String(bytes, offset + 1, length, Charsets.ISO_8859_1)
                        offset += length + 1
                    }
                }
            }
        }
    }
}
