package app.sabr.core.filter

import app.sabr.core.dns.DomainName

/**
 * The user's personal allowlist: sites they unlocked themselves, through the countdown.
 *
 * Threat model: an entry is a usability exception for one site, never a way around Sabr.
 * - An entry is one exact host, plus its `www.` twin. It never unlocks subdomains, so it
 *   cannot unlock a whole platform or namespace.
 * - It lifts the adult and social lists for that host. It lifts the bypass list only for the
 *   few hosts that Sabr's curated `unlockable.txt` names (such as web.archive.org), because
 *   every other bypass entry is a tunnel around the filter.
 * - SafeSearch hosts and their safe targets can never be entered: SafeSearch always applies.
 * - Adding an entry weakens protection, so it waits through the countdown
 *   ([app.sabr.core.protection.ProtectionPolicy.weakens]); removing one is instant.
 * - Entries live inside the signed settings, and Sabr never shows or stores which sites a
 *   user tried to visit: the user types the name (invariant P1).
 */
object Allowlist {
    const val MAX_ENTRIES = 25
    private const val WWW = "www."
    private const val MIN_LABELS = 2

    sealed interface Check {
        data class Allowed(val host: String) : Check
        data object InvalidName : Check
        data object AlreadyAllowed : Check
        data object TooMany : Check
        data object SafeSearchHost : Check
        data object BypassHost : Check
        data object FilterNotReady : Check
    }

    fun check(input: String, current: Set<String>, rules: FilterRules.Ready): Check {
        val domain = parse(input) ?: return Check.InvalidName
        val host = domain.value
        val safeTargets = rules.safeSearch.targets()
        return when {
            host in current -> Check.AlreadyAllowed
            current.size >= MAX_ENTRIES -> Check.TooMany
            variants(host).any { rules.safeSearch.safeTargetFor(it) != null || it.value in safeTargets } ->
                Check.SafeSearchHost
            rules.matchers[BlockCategory.BYPASS]?.matches(domain) != false && host !in rules.unlockableBypassHosts ->
                Check.BypassHost
            else -> Check.Allowed(host)
        }
    }

    fun unlockedCategories(domain: DomainName, allowed: Set<String>, rules: FilterRules.Ready): Set<BlockCategory> {
        if (allowed.isEmpty()) return emptySet()
        val entry = domain.value.takeIf { it in allowed } ?: domain.value.removePrefix(WWW).takeIf { it in allowed }
        if (entry == null || rules.safeSearch.safeTargetFor(domain) != null) return emptySet()
        return buildSet {
            add(BlockCategory.ADULT)
            add(BlockCategory.SOCIAL)
            if (entry in rules.unlockableBypassHosts) add(BlockCategory.BYPASS)
        }
    }

    /** Reads Sabr's curated `unlockable.txt`: one host per line, `#` comments. */
    fun parseUnlockable(text: String): Set<String> = text.lineSequence()
        .map { it.substringBefore('#').trim() }
        .filter { it.isNotEmpty() }
        .map { line -> requireNotNull(DomainName.parse(line)) { "Invalid unlockable host: $line" }.value }
        .toSet()

    private fun parse(input: String): DomainName? {
        val trimmed = input.trim().lowercase()
            .removePrefix("https://").removePrefix("http://")
            .substringBefore('/')
        val domain = DomainName.parse(trimmed.removePrefix(WWW)) ?: return null
        return domain.takeIf { it.value.count { character -> character == '.' } + 1 >= MIN_LABELS }
    }

    private fun variants(host: String): List<DomainName> = listOfNotNull(
        DomainName.parse(host),
        DomainName.parse(WWW + host),
    )
}
