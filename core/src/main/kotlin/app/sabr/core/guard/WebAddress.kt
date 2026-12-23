package app.sabr.core.guard

import app.sabr.core.dns.DomainName
import java.net.URLDecoder
import java.util.Locale

/** A web address as a browser's address bar shows it. */
data class WebAddress(val host: String, val path: String) {

    companion object {
        private val searchParameters = setOf("q", "p", "query", "text", "search", "search_query")

        /** What was searched for: the bar's own words, or the query inside a results page's address. */
        fun searchIn(text: String): String {
            if (parse(text) == null) return text
            return text.substringAfter('?', "").substringBefore('#').split('&')
                .filter { it.substringBefore('=') in searchParameters }
                .joinToString(" ") { decode(it.substringAfter('=', "")) }
        }

        private fun decode(value: String): String =
            runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

        /**
         * Reads the text of an address bar. Returns null for anything that is not an address, such
         * as a half-typed search, so a search is never mistaken for a site.
         */
        fun parse(text: String): WebAddress? {
            val trimmed = text.trim()
            if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null
            val withoutScheme = trimmed.substringAfter("://", trimmed)
            val authority = withoutScheme.takeWhile { it !in "/?#" }
            val domain = DomainName.parse(authority.substringAfterLast('@').substringBefore(':')) ?: return null
            if ('.' !in domain.value) return null
            val path = withoutScheme.drop(authority.length).takeWhile { it !in "?#" }.trim('/')
            return WebAddress(domain.value, path.lowercase(Locale.ROOT))
        }
    }
}
