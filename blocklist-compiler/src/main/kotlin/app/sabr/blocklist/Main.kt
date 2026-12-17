package app.sabr.blocklist

import java.io.File

fun main(args: Array<String>) {
    val options = args.toList().chunked(2).associate { (key, value) -> key.removePrefix("--") to value }
    fun path(name: String): File = File(requireNotNull(options[name]) { "Missing --$name" })
    val compiler = BlocklistCompiler(
        sourcesFile = path("sources"),
        curatedDirectory = path("curated"),
        outputDirectory = path("output"),
        fetcher = PinnedSourceFetcher(path("cache")),
    )
    compiler.compile().forEach { category ->
        println("${category.name}: ${category.domainCount} domains, ${category.bytes / BYTES_PER_KILOBYTE} KB")
    }
}

private const val BYTES_PER_KILOBYTE = 1024
