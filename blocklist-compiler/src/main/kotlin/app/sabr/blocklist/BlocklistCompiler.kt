package app.sabr.blocklist

import app.sabr.core.blocklist.GolombCodedSet
import app.sabr.core.blocklist.GolombCodedSetWriter
import app.sabr.core.blocklist.GolombDomainMatcher
import app.sabr.core.dns.DomainName
import java.io.File
import java.nio.ByteBuffer

class NeverBlockException(message: String) : Exception(message)

class BlocklistCompiler(
    private val sourcesFile: File,
    private val curatedDirectory: File,
    private val outputDirectory: File,
    private val fetcher: SourceFetcher,
) {

    fun compile(): List<CompiledCategory> {
        val sources = PinnedSource.parseAll(sourcesFile.readText())
        checkCategories(sources)
        val guard = PublicSuffixGuard(
            publicSuffixes = PublicSuffixList.parse(fetcher.fetch(publicSuffixSource(sources))),
            decisions = PublicSuffixGuard.parseDecisions(
                requiredCuratedFile(PublicSuffixGuard.DECISIONS_FILE).readText(),
            ),
        )
        val compiled = CATEGORIES.map { category ->
            val guarded = guard.apply(category, rawDomains(category, sources.filter { it.category == category }))
            val domains = withoutRedundantChildren(guarded.domains)
            val encoded = GolombCodedSetWriter.encode(domains)
            CompiledCategory(category, domains.size, encoded, guarded.kept, guarded.dropped)
        }
        checkNeverBlocked(compiled)
        val target = File(outputDirectory, ASSET_FOLDER).apply { mkdirs() }
        compiled.forEach { File(target, "${it.name}$SET_EXTENSION").writeBytes(it.encoded) }
        PASS_THROUGH_FILES.forEach { name -> File(curatedDirectory, name).copyTo(File(target, name), overwrite = true) }
        return compiled
    }

    private fun checkCategories(sources: List<PinnedSource>) {
        val unknown = sources.map { it.category }.filter { it !in CATEGORIES && it != PUBLIC_SUFFIX_CATEGORY }.distinct()
        require(unknown.isEmpty()) { "Unknown categories in ${sourcesFile.name}: $unknown" }
    }

    private fun publicSuffixSource(sources: List<PinnedSource>): PinnedSource =
        sources.singleOrNull { it.category == PUBLIC_SUFFIX_CATEGORY }
            ?: throw PublicSuffixException("${sourcesFile.name} must pin exactly one $PUBLIC_SUFFIX_CATEGORY source")

    private fun requiredCuratedFile(name: String): File =
        File(curatedDirectory, name).takeIf(File::exists) ?: throw IntegrityException("Missing ${curatedDirectory.name}/$name")

    private fun rawDomains(category: String, sources: List<PinnedSource>): List<String> =
        sources.flatMap { DomainListParser.parse(fetcher.fetch(it)) } +
            File(curatedDirectory, "$category$LIST_EXTENSION").takeIf(File::exists)?.let {
                DomainListParser.parse(it.readText())
            }.orEmpty()

    // Runs after the public-suffix guard, so that dropping `co.cz` brings back the individual `.co.cz` sites
    // that the lists name instead of losing them as children of an entry that is no longer there.
    private fun withoutRedundantChildren(domains: List<String>): List<String> {
        val unique = domains.toHashSet()
        return unique.filter { domain -> !hasListedParent(domain, unique) }.sorted()
    }

    private fun hasListedParent(domain: String, all: Set<String>): Boolean =
        DomainName.parse(domain)?.selfAndParents()?.drop(1)?.any(all::contains) == true

    /**
     * Reads every compiled set back exactly as the app does and fails the build if any name in
     * `must-never-block.txt` would be blocked. Checking the compiled sets, not the raw lists, also catches
     * hash collisions and matching on a blocked parent.
     */
    private fun checkNeverBlocked(compiled: List<CompiledCategory>) {
        val mustNeverBlock = DomainListParser.parse(requiredCuratedFile(NEVER_BLOCK_FILE).readText())
        if (mustNeverBlock.isEmpty()) throw NeverBlockException("$NEVER_BLOCK_FILE is empty")
        val blocked = compiled.flatMap { category ->
            val matcher = GolombDomainMatcher(GolombCodedSet.read(ByteBuffer.wrap(category.encoded)))
            mustNeverBlock.filter { name -> DomainName.parse(name)?.let(matcher::matches) == true }
                .map { "${category.name}: $it" }
        }
        if (blocked.isNotEmpty()) {
            throw NeverBlockException(
                "These names are in $NEVER_BLOCK_FILE but the compiled blocklists would block them:\n" +
                    blocked.joinToString("\n") { "  $it" },
            )
        }
    }

    class CompiledCategory(
        val name: String,
        val domainCount: Int,
        val encoded: ByteArray,
        val keptPublicSuffixes: List<String>,
        val droppedPublicSuffixes: List<String>,
    ) {
        val bytes: Int get() = encoded.size
    }

    companion object {
        const val ASSET_FOLDER = "blocklists"
        const val SET_EXTENSION = ".gcs"
        const val PUBLIC_SUFFIX_CATEGORY = "public-suffix-list"
        const val NEVER_BLOCK_FILE = "must-never-block.txt"
        private const val LIST_EXTENSION = ".txt"
        val CATEGORIES = listOf("adult", "bypass", "social")
        val PASS_THROUGH_FILES = listOf("safesearch.txt", "resolver-routes.txt", "unlockable.txt")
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
