package app.sabr.core.filter

import app.sabr.core.dns.DomainName

class SafeSearchRules private constructor(private val targets: Map<String, DomainName>) {

    val size: Int get() = targets.size

    fun safeTargetFor(domain: DomainName): DomainName? = targets[domain.value]

    fun targets(): Set<String> = targets.values.mapTo(HashSet()) { it.value }

    companion object {
        private const val TARGET_SEPARATOR = ':'

        fun parse(text: String): SafeSearchRules {
            val targets = mutableMapOf<String, DomainName>()
            text.lineSequence()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    val target = requireNotNull(DomainName.parse(line.substringBefore(TARGET_SEPARATOR))) {
                        "Invalid SafeSearch target in: $line"
                    }
                    line.substringAfter(TARGET_SEPARATOR).split(' ', '\t')
                        .filter { it.isNotBlank() }
                        .forEach { host ->
                            val source = requireNotNull(DomainName.parse(host)) { "Invalid SafeSearch host: $host" }
                            targets[source.value] = target
                        }
                }
            return SafeSearchRules(targets)
        }
    }
}
