package app.sabr.core.blocklist

import app.sabr.core.dns.DomainName
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

class BlocklistPerformanceTest {

    @Test
    fun `a million entry list answers lookups in microseconds from a memory map`() {
        val domains = List(1_000_000) { "site$it.adult-example.test" }
        val file = File.createTempFile("blocklist", ".gcs").apply {
            deleteOnExit()
            writeBytes(GolombCodedSetWriter.encode(domains))
        }
        val runtime = Runtime.getRuntime()
        val heapBefore = runtime.totalMemory() - runtime.freeMemory()
        val mapped = FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
            channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())
        }
        val matcher = GolombDomainMatcher(GolombCodedSet.read(mapped))
        val heapAfter = runtime.totalMemory() - runtime.freeMemory()
        val queries = List(100_000) { DomainName.parse("www.lookup$it.example.org")!! }
        repeat(2) { queries.forEach(matcher::matches) }
        val started = System.nanoTime()
        queries.forEach(matcher::matches)
        val microsPerQuery = (System.nanoTime() - started) / 1_000.0 / queries.size
        println(
            "lookup: %.2f µs per query, file: %d KB, heap delta: %d KB".format(
                microsPerQuery,
                file.length() / 1024,
                (heapAfter - heapBefore) / 1024,
            ),
        )
        assertTrue("µs per query: $microsPerQuery", microsPerQuery < 50.0)
        assertTrue("file KB: ${file.length() / 1024}", file.length() < 4_000_000)
        assertTrue("heap delta KB: ${(heapAfter - heapBefore) / 1024}", heapAfter - heapBefore < 8_000_000)
    }
}
