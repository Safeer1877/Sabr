package app.sabr.core.guard

/** Questions the rules ask about the screen. Android answers them from the accessibility tree. */
interface ScreenQuery {
    /** A visible view has this resource name (without the package prefix). */
    fun shows(viewId: String): Boolean

    /** A visible view has this resource name and is selected, such as the open tab. */
    fun isSelected(viewId: String): Boolean

    /** A selected view is labelled with this word, such as "Reels" or "Reels, tab 3 of 5". */
    fun isSelectedLabel(label: String): Boolean
}

/**
 * Recognises endless short-video screens (Reels, Shorts, Spotlight) so that only they are closed
 * and the rest of the app keeps working. The rules are data (`guard/short-video.txt`), because
 * apps rename their views and a rule must be easy to review and correct.
 */
class ShortVideoRules private constructor(
    private val appRules: Map<String, List<Rule>>,
    private val addressPrefixes: List<String>,
) {
    val packages: Set<String> get() = appRules.keys

    /** True for apps that are nothing but short videos. Stepping back does not leave them. */
    fun isWholeApp(packageName: String): Boolean = appRules[packageName].orEmpty().any { it.kind == Kind.APP }

    fun matches(packageName: String, screen: ScreenQuery): Boolean =
        appRules[packageName].orEmpty().any { rule ->
            when (rule.kind) {
                Kind.APP -> true
                Kind.ID -> screen.shows(rule.value)
                Kind.SELECTED_ID -> screen.isSelected(rule.value)
                Kind.SELECTED_LABEL -> screen.isSelectedLabel(rule.value)
                Kind.ADDRESS -> false
            }
        }

    /** True for web addresses such as `youtube.com/shorts/…`, on any subdomain. */
    fun matchesAddress(address: WebAddress): Boolean = addressPrefixes.any { prefix ->
        val host = prefix.substringBefore('/')
        val path = prefix.substringAfter('/', missingDelimiterValue = "")
        val isSameSite = address.host == host || address.host.endsWith(".$host")
        isSameSite && (path.isEmpty() || address.path == path || address.path.startsWith("$path/"))
    }

    private enum class Kind(val keyword: String) {
        APP("app"),
        ID("id"),
        SELECTED_ID("selected-id"),
        SELECTED_LABEL("selected-label"),
        ADDRESS("address"),
    }

    private class Rule(val kind: Kind, val value: String)

    companion object {
        /** Each line is `package kind value`, or `web address host/path`. `#` starts a comment. */
        fun parse(text: String): ShortVideoRules {
            val rules = LinkedHashMap<String, MutableList<Rule>>()
            val addresses = mutableListOf<String>()
            text.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.forEach { line ->
                val fields = line.split(whitespace, limit = FIELD_COUNT)
                val kind = Kind.entries.firstOrNull { it.keyword == fields.getOrNull(1) }
                requireNotNull(kind) { "Unknown rule kind in: $line" }
                val value = fields.getOrElse(2) { "" }
                require(kind == Kind.APP || value.isNotEmpty()) { "Missing value in: $line" }
                if (kind == Kind.ADDRESS) {
                    addresses += value.trimEnd('/')
                } else {
                    rules.getOrPut(fields[0], ::mutableListOf) += Rule(kind, value)
                }
            }
            return ShortVideoRules(rules, addresses)
        }

        private const val FIELD_COUNT = 3
        private val whitespace = Regex("\\s+")
    }
}
