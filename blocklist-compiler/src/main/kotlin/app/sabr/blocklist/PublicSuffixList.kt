package app.sabr.blocklist

import app.sabr.core.dns.DomainName

/**
 * The Public Suffix List (https://publicsuffix.org): names under which anyone can register their own site,
 * such as `co.uk`, `co.cz`, `github.io` or `ngrok.io`.
 *
 * Sabr blocks a listed name together with every name under it, so a public suffix in a blocklist blocks
 * thousands of unrelated sites. The compiler uses this class to find such entries before they ship.
 * Both the ICANN and the PRIVATE sections are used, because a private suffix like `dynu.net` hosts
 * independent sites just as `co.cz` does.
 */
class PublicSuffixList private constructor(
    private val rules: Set<String>,
    private val wildcardParents: Set<String>,
    private val exceptions: Set<String>,
) {

    val ruleCount: Int get() = rules.size + wildcardParents.size + exceptions.size

    /** True when [domain] is itself a public suffix, following the PSL algorithm including `*.` and `!` rules. */
    fun isPublicSuffix(domain: String): Boolean {
        if (domain in exceptions) return false
        if (domain in rules) return true
        val separator = domain.indexOf(LABEL_SEPARATOR)
        // The PSL's implicit "*" rule: every top-level domain is a public suffix.
        if (separator < 0) return true
        return domain.substring(separator + 1) in wildcardParents
    }

    companion object {
        private const val LABEL_SEPARATOR = '.'
        private const val COMMENT = "//"
        private const val WILDCARD = "*."
        private const val EXCEPTION = "!"

        fun parse(text: String): PublicSuffixList {
            val rules = HashSet<String>()
            val wildcardParents = HashSet<String>()
            val exceptions = HashSet<String>()
            text.lineSequence()
                .map(String::trim)
                .filter { it.isNotEmpty() && !it.startsWith(COMMENT) }
                .map { it.split(' ', '\t').first() }
                .forEach { rule ->
                    when {
                        rule.startsWith(EXCEPTION) -> exceptions += normalize(rule.removePrefix(EXCEPTION), rule)
                        rule.startsWith(WILDCARD) -> wildcardParents += normalize(rule.removePrefix(WILDCARD), rule)
                        else -> rules += normalize(rule, rule)
                    }
                }
            if (rules.isEmpty()) throw IntegrityException("The Public Suffix List is empty")
            return PublicSuffixList(rules, wildcardParents, exceptions)
        }

        // A rule that cannot be read must stop the build: skipping it could let a public suffix through.
        private fun normalize(name: String, rule: String): String =
            DomainName.parse(name)?.value ?: throw IntegrityException("Unreadable Public Suffix List rule: $rule")
    }
}
