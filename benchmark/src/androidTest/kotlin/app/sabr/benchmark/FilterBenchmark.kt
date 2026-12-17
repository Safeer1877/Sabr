package app.sabr.benchmark

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sabr.core.blocklist.GolombCodedSet
import app.sabr.core.blocklist.GolombCodedSetWriter
import app.sabr.core.blocklist.GolombDomainMatcher
import app.sabr.core.dns.DnsMessageWriter
import app.sabr.core.dns.DnsRecordType
import app.sabr.core.dns.DomainName
import app.sabr.core.filter.BlockCategory
import app.sabr.core.filter.DnsQueryDecider
import app.sabr.core.filter.DnsResponder
import app.sabr.core.filter.FilterRules
import app.sabr.core.filter.SafeSearchRules
import app.sabr.core.packet.UdpDatagram
import app.sabr.core.packet.UdpPacketCodec
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * The filter's per-query cost on a real (non-debuggable) Android runtime.
 *
 * The blocklist is synthetic but built with the shipped parameters (Rice 26 bits, blocks of
 * 64) and memory-mapped from a file, as the app maps its asset. Per-lookup cost depends on those
 * parameters and on the number of labels probed, not on the list's contents. Each benchmark
 * cycles through many different names so caches see realistic variety.
 */
@RunWith(AndroidJUnit4::class)
class FilterBenchmark {

    @get:Rule
    val benchmark = BenchmarkRule()

    private val matcher = GolombDomainMatcher(mappedSet())
    private val rules = FilterRules.Ready(
        matchers = BlockCategory.entries.associateWith { matcher },
        safeSearch = SafeSearchRules.parse(""),
    )
    private val decider = DnsQueryDecider({ rules }, { BlockCategory.entries.toSet() })
    private val responder = DnsResponder(decider, upstream = { null }, blockListener = {})
    private val missNames = List(NAMES) { DomainName.parse("cdn$it.images.example$it.org")!! }
    private val missStrings = missNames.map { it.value }
    private val blockedQueries = List(NAMES) {
        DnsMessageWriter.newQuery(DomainName.parse("www.member$it.blocked.test")!!, DnsRecordType.A)
    }
    private val packets = blockedQueries.map { query ->
        UdpPacketCodec.buildReply(UdpDatagram(UdpPacketCodec.IPV4, RESOLVER, CLIENT, PORT, DNS_PORT, query), query)
    }

    @Test
    fun matcherMissFourLabels() {
        var index = 0
        benchmark.measureRepeated {
            matcher.matches(missNames[index++ % NAMES])
        }
    }

    @Test
    fun deciderMissFourLabelsIncludingParse() {
        var index = 0
        benchmark.measureRepeated {
            decider.decide(missStrings[index++ % NAMES], DnsRecordType.A)
        }
    }

    @Test
    fun responderBlockedQueryEndToEnd() {
        var index = 0
        benchmark.measureRepeated {
            responder.respond(blockedQueries[index++ % NAMES])
        }
    }

    @Test
    fun packetParseAndReply() {
        var index = 0
        benchmark.measureRepeated {
            val packet = packets[index++ % NAMES]
            val datagram = UdpPacketCodec.readUdp(packet, packet.size)!!
            UdpPacketCodec.buildReply(datagram, datagram.payload)
        }
    }

    private fun mappedSet(): GolombCodedSet {
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "benchmark.gcs")
        if (!file.exists()) {
            file.writeBytes(GolombCodedSetWriter.encode(List(LIST_SIZE) { "member$it.blocked.test" }))
        }
        val mapped = FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
            channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())
        }
        return GolombCodedSet.read(mapped)
    }

    private companion object {
        const val LIST_SIZE = 250_000
        const val NAMES = 4_096
        const val PORT = 40_000
        const val DNS_PORT = 53
        val RESOLVER = byteArrayOf(192.toByte(), 0, 2, 2)
        val CLIENT = byteArrayOf(192.toByte(), 0, 2, 1)
    }
}
