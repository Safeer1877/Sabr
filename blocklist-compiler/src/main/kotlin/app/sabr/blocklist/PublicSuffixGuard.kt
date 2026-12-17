package app.sabr.blocklist

import app.sabr.core.dns.DomainName

class PublicSuffixException(message: String) : Exception(message)

/** What to do with a blocklist entry that is a public suffix. */
enum class SuffixAction {
    /** Ship it: block the suffix and every site under it. Only when everything under it serves one purpose. */
    KEEP,

    /** Leave it out. Individual sites under it that the lists name are still blocked. */
    DROP,
}

data class SuffixDecision(val action: SuffixAction, val category: String, val suffix: String)

/**
 * Refuses public suffixes in blocklists unless `blocklists/curated/public-suffix-decisions.txt` records an
 * explicit decision for that exact entry and category. This protects invariant L1 (never break the
 * internet): one public suffix such as `co.cz` would otherwise block every site registered under it.
 */
class PublicSuffixGuard(
    private val publicSuffixes: PublicSuffixList,
    private val decisions: List<SuffixDecision>,
) {

    private val decisionByEntry: Map<Pair<String, String>, SuffixAction> =
        decisions.associate { (it.category to it.suffix) to it.action }

    init {
        val problems = decisions.mapNotNull { decision ->
            when {
                decision.category !in BlocklistCompiler.CATEGORIES ->
                    "${decision.category} ${decision.suffix}: unknown category ${decision.category}"
                !publicSuffixes.isPublicSuffix(decision.suffix) ->
                    "${decision.category} ${decision.suffix}: not a public suffix, so it needs no decision"
                else -> null
            }
        } + decisions.groupBy { it.category to it.suffix }.filterValues { it.size > 1 }.keys.map { (category, suffix) ->
            "$category $suffix: decided more than once"
        }
        if (problems.isNotEmpty()) {
            throw PublicSuffixException("$DECISIONS_FILE has problems:\n" + problems.joinToString("\n") { "  $it" })
        }
    }

    /** The result of [apply]: the entries to compile, plus what the guard did, for the build log. */
    data class Result(val domains: List<String>, val kept: List<String>, val dropped: List<String>)

    /**
     * Returns [domains] without the public suffixes decided as [SuffixAction.DROP]. Throws
     * [PublicSuffixException] listing every public suffix that has no decision, so the build fails.
     */
    fun apply(category: String, domains: Collection<String>): Result {
        val kept = ArrayList<String>()
        val dropped = ArrayList<String>()
        val undecided = ArrayList<String>()
        val allowed = domains.filter { domain ->
            if (!publicSuffixes.isPublicSuffix(domain)) return@filter true
            when (decisionByEntry[category to domain]) {
                SuffixAction.KEEP -> kept += domain
                SuffixAction.DROP -> dropped += domain
                null -> undecided += domain
            }
            decisionByEntry[category to domain] == SuffixAction.KEEP
        }
        if (undecided.isNotEmpty()) {
            val names = undecided.distinct().sorted()
            throw PublicSuffixException(
                "The $category list contains ${names.size} public suffix(es) with no decision. Blocking one blocks " +
                    "every site registered under it. Add a line for each to $DECISIONS_FILE " +
                    "(\"drop $category <name>\", or \"keep $category <name>\" only when everything under it " +
                    "serves one purpose):\n" + names.joinToString("\n") { "  $it" },
            )
        }
        return Result(allowed, kept.distinct().sorted(), dropped.distinct().sorted())
    }

    companion object {
        const val DECISIONS_FILE = "public-suffix-decisions.txt"
        private const val FIELD_COUNT = 3

        fun parseDecisions(text: String): List<SuffixDecision> = text.lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter(String::isNotEmpty)
            .map { line ->
                val fields = line.split(' ', '\t').filter(String::isNotEmpty)
                if (fields.size != FIELD_COUNT) {
                    throw PublicSuffixException("$DECISIONS_FILE: expected \"keep|drop category name\" in: $line")
                }
                val action = SuffixAction.entries.firstOrNull { it.name.equals(fields[0], ignoreCase = true) }
                    ?: throw PublicSuffixException("$DECISIONS_FILE: unknown action ${fields[0]} in: $line")
                val suffix = DomainName.parse(fields[2])?.value
                    ?: throw PublicSuffixException("$DECISIONS_FILE: not a domain name in: $line")
                SuffixDecision(action, fields[1], suffix)
            }
            .toList()
    }
}
