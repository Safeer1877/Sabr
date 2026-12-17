package app.sabr.blocklist

import app.sabr.core.blocklist.GolombCodedSetWriter
import app.sabr.core.dns.DomainName
import java.io.File

class BlocklistCompiler(
    private val sourcesFile: File,
    private val curatedDirectory: File,
    private val outputDirectory: File,
    private val fetcher: PinnedSourceFetcher,
) {

    fun compile(): List<CompiledCategory> {
        val sources = PinnedSource.parseAll(sourcesFile.readText())
        val target = File(outputDirectory, ASSET_FOLDER).apply { mkdirs() }
        val compiled = CATEGORIES.map { category ->
            val domains = collectDomains(category, sources.filter { it.category == category })
            val encoded = GolombCodedSetWriter.encode(domains)
            File(target, "$category$SET_EXTENSION").writeBytes(encoded)
            CompiledCategory(category, domains.size, encoded.size)
        }
        PASS_THROUGH_FILES.forEach { name -> File(curatedDirectory, name).copyTo(File(target, name), overwrite = true) }
        return compiled
    }

    private fun collectDomains(category: String, sources: List<PinnedSource>): List<String> {
        val raw = sources.flatMap { DomainListParser.parse(fetcher.fetch(it)) } +
            File(curatedDirectory, "$category$LIST_EXTENSION").takeIf(File::exists)?.let {
                DomainListParser.parse(it.readText())
            }.orEmpty()
        val unique = raw.toHashSet()
        return unique.filter { domain -> !hasListedParent(domain, unique) }.sorted()
    }

    private fun hasListedParent(domain: String, all: Set<String>): Boolean =
        DomainName.parse(domain)?.selfAndParents()?.drop(1)?.any(all::contains) == true

    data class CompiledCategory(val name: String, val domainCount: Int, val bytes: Int)

    companion object {
        const val ASSET_FOLDER = "blocklists"
        const val SET_EXTENSION = ".gcs"
        private const val LIST_EXTENSION = ".txt"
        val CATEGORIES = listOf("adult", "bypass", "social")
        val PASS_THROUGH_FILES = listOf("safesearch.txt", "resolver-routes.txt")
    }
}

object DomainListParser {
    private val hostsAddresses = setOf("0.0.0.0", "127.0.0.1", "::", "::1")

    fun parse(text: String): List<String> = text.lineSequence()
        .map { it.substringBefore('#').trim() }
        .filter { it.isNotEmpty() && !it.startsWith("!") }
        .mapNotNull { line ->
            val fields = line.split(' ', '\t').filter(String::isNotEmpty)
            val candidate = if (fields.size > 1 && fields[0] in hostsAddresses) fields[1] else fields[0]
            DomainName.parse(candidate.removePrefix("*."))?.value
        }
        .toList()
}
